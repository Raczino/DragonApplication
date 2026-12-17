package com.raczkowski.app.payment.service;

import com.raczkowski.app.accountPremium.entity.PlanPrice;
import com.raczkowski.app.accountPremium.entity.Subscription;
import com.raczkowski.app.accountPremium.entity.SubscriptionPlan;
import com.raczkowski.app.accountPremium.repository.PlanPriceRepository;
import com.raczkowski.app.accountPremium.repository.SubscriptionPlanRepository;
import com.raczkowski.app.accountPremium.repository.SubscriptionRepository;
import com.raczkowski.app.accountPremium.service.SubscriptionService;
import com.raczkowski.app.enums.CurrencyCode;
import com.raczkowski.app.enums.PremiumAccountRange;
import com.raczkowski.app.exceptions.ErrorMessages;
import com.raczkowski.app.exceptions.ResponseException;
import com.raczkowski.app.payment.entity.PaymentRecord;
import com.raczkowski.app.payment.entity.PaymentStatus;
import com.raczkowski.app.payment.exception.InvalidStripeSignatureException;
import com.raczkowski.app.payment.repository.PaymentRecordRepository;
import com.raczkowski.app.user.AppUser;
import com.stripe.exception.ApiException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.EventDataObjectDeserializer;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import com.stripe.param.checkout.SessionCreateParams;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StripeServiceTest {

    @Mock private PaymentRecordRepository paymentRecordRepository;
    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private SubscriptionService subscriptionService;
    @Mock private PlanPriceRepository planPriceRepository;
    @Mock private SubscriptionPlanRepository subscriptionPlanRepository;

    @InjectMocks private StripeService stripeService;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(stripeService, "webhookSecret", "whsec_test");
        ReflectionTestUtils.setField(stripeService, "successUrl", "http://localhost/success");
        ReflectionTestUtils.setField(stripeService, "cancelUrl", "http://localhost/cancel");
    }

    @Test
    void shouldThrowInvalidSignatureExceptionOnBadSignature() {
        try (MockedStatic<Webhook> webhookMock = Mockito.mockStatic(Webhook.class)) {
            webhookMock.when(() -> Webhook.constructEvent(any(), any(), any()))
                    .thenThrow(new SignatureVerificationException("bad sig", "sig_header"));

            assertThrows(InvalidStripeSignatureException.class,
                    () -> stripeService.handleWebhookEvent("payload", "bad_sig"));
        }
    }

    @Test
    void shouldReturnEarlyWhenEventTypeIsNotCheckoutCompleted() {
        Event event = mock(Event.class);
        when(event.getType()).thenReturn("payment_intent.created");

        try (MockedStatic<Webhook> webhookMock = Mockito.mockStatic(Webhook.class)) {
            webhookMock.when(() -> Webhook.constructEvent(any(), any(), any())).thenReturn(event);

            stripeService.handleWebhookEvent("payload", "sig");

            verifyNoInteractions(paymentRecordRepository, subscriptionRepository, subscriptionService);
        }
    }

    @Test
    void shouldReturnEarlyWhenPaymentAlreadyCompleted() {
        // Minimal event — only getId() is called before the early return
        Event event = buildMinimalEvent("sess_abc");

        PaymentRecord completed = mock(PaymentRecord.class);
        when(completed.getStatus()).thenReturn(PaymentStatus.COMPLETED);
        when(paymentRecordRepository.findByStripeSessionId("sess_abc"))
                .thenReturn(Optional.of(completed));

        try (MockedStatic<Webhook> webhookMock = Mockito.mockStatic(Webhook.class)) {
            webhookMock.when(() -> Webhook.constructEvent(any(), any(), any())).thenReturn(event);

            stripeService.handleWebhookEvent("payload", "sig");

            verify(subscriptionService, never()).createSubscriptionForUser(any(), any());
            verify(subscriptionService, never()).renewSubscription(any(), any());
        }
    }

    @Test
    void shouldCreateSubscriptionForNewUser() {
        Event event = buildCheckoutEvent("10", "MONTHLY", "PLN", "sess_new");
        when(paymentRecordRepository.findByStripeSessionId("sess_new")).thenReturn(Optional.empty());
        when(subscriptionRepository.findByUserId(10L)).thenReturn(Optional.empty());

        try (MockedStatic<Webhook> webhookMock = Mockito.mockStatic(Webhook.class)) {
            webhookMock.when(() -> Webhook.constructEvent(any(), any(), any())).thenReturn(event);

            stripeService.handleWebhookEvent("payload", "sig");

            verify(subscriptionService).createSubscriptionForUser(10L, PremiumAccountRange.MONTHLY);
            verify(subscriptionService, never()).renewSubscription(any(), any());
        }
    }

    @Test
    void shouldRenewSubscriptionForExistingUser() {
        Event event = buildCheckoutEvent("20", "YEARLY", "PLN", "sess_renew");
        when(paymentRecordRepository.findByStripeSessionId("sess_renew")).thenReturn(Optional.empty());
        when(subscriptionRepository.findByUserId(20L)).thenReturn(Optional.of(mock(Subscription.class)));

        try (MockedStatic<Webhook> webhookMock = Mockito.mockStatic(Webhook.class)) {
            webhookMock.when(() -> Webhook.constructEvent(any(), any(), any())).thenReturn(event);

            stripeService.handleWebhookEvent("payload", "sig");

            verify(subscriptionService).renewSubscription(20L, PremiumAccountRange.YEARLY);
            verify(subscriptionService, never()).createSubscriptionForUser(any(), any());
        }
    }

    @Test
    void shouldMarkExistingPendingPaymentRecordAsCompleted() {
        // getAmountTotal() not needed — existing record branch doesn't use it
        Event event = buildCheckoutEventWithoutAmount("5", "HALF_YEAR", "PLN", "sess_pending");

        PaymentRecord pending = new PaymentRecord();
        pending.setStatus(PaymentStatus.PENDING);
        when(paymentRecordRepository.findByStripeSessionId("sess_pending"))
                .thenReturn(Optional.of(pending));
        when(subscriptionRepository.findByUserId(5L)).thenReturn(Optional.empty());

        try (MockedStatic<Webhook> webhookMock = Mockito.mockStatic(Webhook.class)) {
            webhookMock.when(() -> Webhook.constructEvent(any(), any(), any())).thenReturn(event);

            stripeService.handleWebhookEvent("payload", "sig");

            verify(paymentRecordRepository).save(pending);
            verify(subscriptionService).createSubscriptionForUser(5L, PremiumAccountRange.HALF_YEAR);
        }
    }

    @Test
    void shouldCreateCheckoutSessionAndSavePaymentRecord() {
        AppUser user = new AppUser();
        user.setId(1L);

        SubscriptionPlan plan = new SubscriptionPlan();
        plan.setId(5L);

        PlanPrice price = mock(PlanPrice.class);
        when(price.getAmount()).thenReturn(new BigDecimal("99.99"));

        when(subscriptionPlanRepository.getSubscriptionPlanBySubscriptionType(PremiumAccountRange.MONTHLY))
                .thenReturn(Optional.of(plan));
        when(planPriceRepository.lockByPlanAndCurrency(5L, CurrencyCode.PLN))
                .thenReturn(Optional.of(price));

        Session session = mock(Session.class);
        when(session.getId()).thenReturn("sess_ok");
        when(session.getUrl()).thenReturn("https://checkout.stripe.com/pay/sess_ok");

        try (MockedStatic<Session> sessionMock = Mockito.mockStatic(Session.class)) {
            sessionMock.when(() -> Session.create(any(SessionCreateParams.class)))
                    .thenReturn(session);

            String url = stripeService.createCheckoutSession(user, PremiumAccountRange.MONTHLY, CurrencyCode.PLN);

            assertEquals("https://checkout.stripe.com/pay/sess_ok", url);

            ArgumentCaptor<PaymentRecord> captor = ArgumentCaptor.forClass(PaymentRecord.class);
            verify(paymentRecordRepository).save(captor.capture());
            PaymentRecord saved = captor.getValue();
            assertEquals(1L, saved.getUserId());
            assertEquals("sess_ok", saved.getStripeSessionId());
            assertEquals(PremiumAccountRange.MONTHLY, saved.getPlanType());
            assertEquals(CurrencyCode.PLN, saved.getCurrency());
            assertEquals(new BigDecimal("99.99"), saved.getAmount());
            assertEquals(PaymentStatus.PENDING, saved.getStatus());
        }
    }

    @Test
    void shouldThrowWhenSubscriptionPlanNotFoundInCreateCheckout() {
        AppUser user = new AppUser();
        user.setId(1L);

        when(subscriptionPlanRepository.getSubscriptionPlanBySubscriptionType(PremiumAccountRange.MONTHLY))
                .thenReturn(Optional.empty());

        ResponseException ex = assertThrows(ResponseException.class,
                () -> stripeService.createCheckoutSession(user, PremiumAccountRange.MONTHLY, CurrencyCode.PLN));

        assertEquals(ErrorMessages.SUBSCRIPTION_NOT_FOUND, ex.getMessage());
        verifyNoInteractions(planPriceRepository, paymentRecordRepository);
    }

    @Test
    void shouldThrowWhenPlanPriceNotFoundInCreateCheckout() {
        AppUser user = new AppUser();
        user.setId(1L);

        SubscriptionPlan plan = new SubscriptionPlan();
        plan.setId(5L);
        when(subscriptionPlanRepository.getSubscriptionPlanBySubscriptionType(PremiumAccountRange.MONTHLY))
                .thenReturn(Optional.of(plan));
        when(planPriceRepository.lockByPlanAndCurrency(5L, CurrencyCode.PLN))
                .thenReturn(Optional.empty());

        ResponseException ex = assertThrows(ResponseException.class,
                () -> stripeService.createCheckoutSession(user, PremiumAccountRange.MONTHLY, CurrencyCode.PLN));

        assertEquals(ErrorMessages.PLAN_NOT_FOUND, ex.getMessage());
        verifyNoInteractions(paymentRecordRepository);
    }

    @Test
    void shouldThrowInternalErrorWhenStripeExceptionOccurs() {
        AppUser user = new AppUser();
        user.setId(1L);

        SubscriptionPlan plan = new SubscriptionPlan();
        plan.setId(5L);
        PlanPrice price = mock(PlanPrice.class);
        when(price.getAmount()).thenReturn(new BigDecimal("99.99"));

        when(subscriptionPlanRepository.getSubscriptionPlanBySubscriptionType(PremiumAccountRange.MONTHLY))
                .thenReturn(Optional.of(plan));
        when(planPriceRepository.lockByPlanAndCurrency(5L, CurrencyCode.PLN))
                .thenReturn(Optional.of(price));

        try (MockedStatic<Session> sessionMock = Mockito.mockStatic(Session.class)) {
            sessionMock.when(() -> Session.create(any(SessionCreateParams.class)))
                    .thenThrow(new ApiException("stripe error", null, null, 500, null));

            ResponseException ex = assertThrows(ResponseException.class,
                    () -> stripeService.createCheckoutSession(user, PremiumAccountRange.MONTHLY, CurrencyCode.PLN));

            assertEquals(ErrorMessages.INTERNAL_ERROR, ex.getMessage());
            verifyNoInteractions(paymentRecordRepository);
        }
    }

    // Builds a minimal checkout.session.completed event — only getId() reachable before early return
    private Event buildMinimalEvent(String sessionId) {
        Session session = mock(Session.class);
        when(session.getId()).thenReturn(sessionId);

        EventDataObjectDeserializer deserializer = mock(EventDataObjectDeserializer.class);
        when(deserializer.getObject()).thenReturn(Optional.of((StripeObject) session));

        Event event = mock(Event.class);
        when(event.getType()).thenReturn("checkout.session.completed");
        when(event.getDataObjectDeserializer()).thenReturn(deserializer);

        return event;
    }

    // Builds a full checkout event including metadata and amountTotal (new PaymentRecord path)
    private Event buildCheckoutEvent(String userId, String planType, String currency, String sessionId) {
        Session session = mock(Session.class);
        when(session.getId()).thenReturn(sessionId);
        when(session.getMetadata()).thenReturn(Map.of(
                "userId", userId,
                "planType", planType,
                "currency", currency
        ));
        when(session.getAmountTotal()).thenReturn(9900L);

        EventDataObjectDeserializer deserializer = mock(EventDataObjectDeserializer.class);
        when(deserializer.getObject()).thenReturn(Optional.of((StripeObject) session));

        Event event = mock(Event.class);
        when(event.getType()).thenReturn("checkout.session.completed");
        when(event.getDataObjectDeserializer()).thenReturn(deserializer);

        return event;
    }

    // Builds a checkout event without amountTotal (existing PaymentRecord update path)
    private Event buildCheckoutEventWithoutAmount(String userId, String planType, String currency, String sessionId) {
        Session session = mock(Session.class);
        when(session.getId()).thenReturn(sessionId);
        when(session.getMetadata()).thenReturn(Map.of(
                "userId", userId,
                "planType", planType,
                "currency", currency
        ));

        EventDataObjectDeserializer deserializer = mock(EventDataObjectDeserializer.class);
        when(deserializer.getObject()).thenReturn(Optional.of((StripeObject) session));

        Event event = mock(Event.class);
        when(event.getType()).thenReturn("checkout.session.completed");
        when(event.getDataObjectDeserializer()).thenReturn(deserializer);

        return event;
    }
}
