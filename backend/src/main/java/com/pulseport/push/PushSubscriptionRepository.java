package com.pulseport.push;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Push devices (D85). Rows are looked up by their user or token, never listed across users. */
public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {

    Optional<PushSubscription> findByKindAndToken(PushSubscription.Kind kind, String token);

    List<PushSubscription> findByUserIdOrderByLastSeenAtDesc(Long userId);
}
