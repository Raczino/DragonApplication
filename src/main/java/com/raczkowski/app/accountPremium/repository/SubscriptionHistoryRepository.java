package com.raczkowski.app.accountPremium.repository;

import com.raczkowski.app.accountPremium.entity.SubscriptionHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SubscriptionHistoryRepository extends JpaRepository<SubscriptionHistory, Long> {
    List<SubscriptionHistory> findByUserIdOrderByArchivedAtDesc(Long userId);
}
