package com.pulseport.push;

import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.push.dto.PushDtos.ConfigDto;
import com.pulseport.push.dto.PushDtos.SubscribeRequest;
import com.pulseport.push.dto.PushDtos.SubscriptionDto;
import com.pulseport.push.dto.PushDtos.UnsubscribeRequest;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Push devices and delivery (D85). A user registers browsers (WEB) and the Android app (FCM); a
 * pushed in-app notification goes to all of them after its transaction commits, on the push
 * executor. Devices the push service reports gone are removed. Each kind is off while it is not
 * configured, and nothing else depends on it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PushService {

    static final int MAX_DEVICES_PER_USER = 10;

    private final PushProperties properties;
    private final PushSubscriptionRepository repository;
    private final WebPushSender webPushSender;
    private final FcmSender fcmSender;
    private final Clock clock;

    public ConfigDto config() {
        return new ConfigDto(properties.webEnabled(), properties.webEnabled() ? properties.vapidPublicKey() : null, properties.fcmEnabled());
    }

    /** True when any kind of push is configured. */
    public boolean enabled() {
        return properties.webEnabled() || properties.fcmEnabled();
    }

    /** Registers the caller's device; a token already registered moves to the caller. Keeps the newest 10 per user. */
    @Transactional
    public SubscriptionDto subscribe(SubscribeRequest request) {
        Long userId = TenantContext.getUserId();
        String token = request.token().strip();
        boolean web = request.kind() == PushSubscription.Kind.WEB;
        if (web) {
            if (request.p256dh() == null || request.p256dh().isBlank() || request.auth() == null || request.auth().isBlank()) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "p256dh and auth are required for a browser subscription");
            }
            checkEndpoint(token);
        }
        Instant now = Instant.now(clock);
        PushSubscription s = repository.findByKindAndToken(request.kind(), token)
                .orElseGet(() -> PushSubscription.builder().kind(request.kind()).token(token).createdAt(now).build());
        s.setUserId(userId);
        s.setP256dh(web ? request.p256dh().strip() : null);
        s.setAuth(web ? request.auth().strip() : null);
        s.setLastSeenAt(now);
        s = repository.save(s);
        List<PushSubscription> devices = repository.findByUserIdOrderByLastSeenAtDesc(userId);
        if (devices.size() > MAX_DEVICES_PER_USER) {
            repository.deleteAll(devices.subList(MAX_DEVICES_PER_USER, devices.size()));
        }
        return new SubscriptionDto(s.getId(), s.getKind());
    }

    /** Removes the caller's device; another user's token is left alone. */
    @Transactional
    public void unsubscribe(UnsubscribeRequest request) {
        repository.findByKindAndToken(request.kind(), request.token().strip())
                .filter(s -> s.getUserId().equals(TenantContext.getUserId()))
                .ifPresent(repository::delete);
    }

    /** Sends to every device of the user; called after commit. Failures are logged, never thrown. */
    @Async("pushTaskExecutor")
    public void send(Long userId, PushMessage message) {
        for (PushSubscription s : repository.findByUserIdOrderByLastSeenAtDesc(userId)) {
            PushMessage.Result result = switch (s.getKind()) {
                case WEB -> properties.webEnabled() ? webPushSender.send(s, message) : PushMessage.Result.FAILED;
                case FCM -> properties.fcmEnabled() ? fcmSender.send(s, message) : PushMessage.Result.FAILED;
            };
            if (result == PushMessage.Result.GONE) {
                repository.deleteById(s.getId());
                log.info("Removed push subscription {} ({}): the push service reports it gone", s.getId(), s.getKind());
            }
        }
    }

    /** A browser endpoint must be https to a named public host, so the server never posts into a private network. */
    private void checkEndpoint(String endpoint) {
        URI uri;
        try {
            uri = URI.create(endpoint);
        } catch (IllegalArgumentException e) {
            throw invalidEndpoint();
        }
        String host = uri.getHost();
        if (host == null || uri.getScheme() == null) throw invalidEndpoint();
        if (properties.allowInsecureEndpoints()) return;
        String h = host.toLowerCase(Locale.ROOT);
        boolean ipLiteral = h.startsWith("[") || h.chars().allMatch(c -> Character.isDigit(c) || c == '.');
        if (!"https".equals(uri.getScheme()) || ipLiteral || h.equals("localhost") || h.endsWith(".local") || h.endsWith(".internal")
                || !h.contains(".")) {
            throw invalidEndpoint();
        }
    }

    private static BusinessException invalidEndpoint() {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, "The push endpoint must be an https URL of a push service");
    }
}
