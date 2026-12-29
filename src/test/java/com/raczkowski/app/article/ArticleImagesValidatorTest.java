package com.raczkowski.app.article;

import com.raczkowski.app.accountPremium.service.SubscriptionService;
import com.raczkowski.app.enums.UserRole;
import com.raczkowski.app.exceptions.ErrorMessages;
import com.raczkowski.app.exceptions.ResponseException;
import com.raczkowski.app.user.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ArticleImagesValidatorTest {
    private final SubscriptionService subscriptionService = mock(SubscriptionService.class);
    private final ArticleImagesValidator validator = new ArticleImagesValidator(subscriptionService);
    private final AppUser user = new AppUser();

    @BeforeEach
    void setUp() {
        user.setId(1L);
    }

    private String images(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> "<p>Text</p><p><img src=\"/api/v1/images/" + i + ".jpg\"></p>")
                .collect(Collectors.joining());
    }

    private void premium(boolean active) {
        when(subscriptionService.isSubscriptionActive(1L)).thenReturn(active);
    }

    private String errorFor(String content, String previous) {
        return assertThrows(ResponseException.class, () -> validator.validate(content, previous, user)).getMessage();
    }

    @Test
    void shouldAllowTextWithoutImagesForEveryone() {
        premium(false);
        assertDoesNotThrow(() -> validator.validate("<p>Text about images</p>", null, user));
    }

    @Test
    void shouldRequirePremiumForImages() {
        premium(false);
        assertEquals(ErrorMessages.IMAGES_REQUIRE_PREMIUM, errorFor(images(1), null));
        assertEquals(ErrorMessages.IMAGES_REQUIRE_PREMIUM, errorFor("<IMG/src=x>", null));
    }

    @Test
    void shouldLimitImagesWithPremium() {
        premium(true);
        assertDoesNotThrow(() -> validator.validate(images(5), null, user));
        assertEquals(ErrorMessages.TOO_MANY_IMAGES + 5, errorFor(images(6), null));
    }

    @Test
    void shouldTreatAdminLikePremium() {
        premium(false);
        user.setUserRole(UserRole.ADMIN);
        assertDoesNotThrow(() -> validator.validate(images(5), null, user));
        assertEquals(ErrorMessages.TOO_MANY_IMAGES + 5, errorFor(images(6), null));
    }

    @Test
    void shouldKeepOldImagesAfterPremiumEnds() {
        premium(false);
        assertDoesNotThrow(() -> validator.validate("<p>New text</p>" + images(3), images(3), user));
        assertDoesNotThrow(() -> validator.validate(images(2), images(3), user));
        assertEquals(ErrorMessages.IMAGES_REQUIRE_PREMIUM, errorFor(images(4), images(3)));
        assertEquals(ErrorMessages.IMAGES_REQUIRE_PREMIUM, errorFor("<img src=\"/other.jpg\">", images(3)));
        assertEquals(ErrorMessages.IMAGES_REQUIRE_PREMIUM, errorFor(images(1) + images(1), images(1)));
    }
}
