package com.raczkowski.app.accountPremium.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.persistence.*;
import java.time.ZonedDateTime;

@Entity
@Table(name = "subscription_history")
@Getter
@NoArgsConstructor
public class SubscriptionHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @ManyToOne
    @JoinColumn(name = "subscription_plan_id", nullable = false)
    private SubscriptionPlan subscriptionPlan;

    @Column(name = "start_date", nullable = false)
    private ZonedDateTime startDate;

    @Column(name = "end_date", nullable = false)
    private ZonedDateTime endDate;

    @Column(name = "archived_at", nullable = false)
    private ZonedDateTime archivedAt;

    public SubscriptionHistory(Long userId, SubscriptionPlan subscriptionPlan,
                               ZonedDateTime startDate, ZonedDateTime endDate,
                               ZonedDateTime archivedAt) {
        this.userId = userId;
        this.subscriptionPlan = subscriptionPlan;
        this.startDate = startDate;
        this.endDate = endDate;
        this.archivedAt = archivedAt;
    }
}
