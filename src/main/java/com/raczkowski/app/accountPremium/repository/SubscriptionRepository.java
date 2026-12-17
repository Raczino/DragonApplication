package com.raczkowski.app.accountPremium.repository;

import com.raczkowski.app.accountPremium.entity.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import javax.persistence.LockModeType;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    Optional<Subscription> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Subscription s JOIN FETCH s.user WHERE s.user.id = :userId")
    Optional<Subscription> findByUserIdWithLock(@Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Subscription s JOIN FETCH s.user WHERE s.endDate <= :nowMinute AND s.active = true")
    List<Subscription> findExpiredActiveSubscriptionsWithLock(@Param("nowMinute") ZonedDateTime nowMinute);
}
