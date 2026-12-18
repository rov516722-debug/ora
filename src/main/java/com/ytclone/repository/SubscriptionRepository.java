package com.ytclone.repository;

import com.ytclone.entity.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {
    Optional<Subscription> findBySubscriberIdAndChannelId(Long subscriberId, Long channelId);
    boolean existsBySubscriberIdAndChannelId(Long subscriberId, Long channelId);
    long countByChannelId(Long channelId);

    @Query("SELECT s FROM Subscription s JOIN FETCH s.channel WHERE s.subscriber.id = :subscriberId ORDER BY s.createdAt DESC")
    List<Subscription> findBySubscriberIdWithChannel(@Param("subscriberId") Long subscriberId);
}
