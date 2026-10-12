package com.pulseport.platform;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.notification.BrevoApiEmailSender;
import com.pulseport.notification.EmailDeliveryException;
import com.pulseport.notification.EmailMessage;
import com.pulseport.notification.EmailSender;
import com.pulseport.notification.MailProperties;
import com.pulseport.platform.dto.TestEmailResultDto;
import com.pulseport.security.TenantContext;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Sends a short test email to the calling Platform Admin, synchronously through the configured
 * {@link EmailSender}, to diagnose delivery on staging. Only ever to the admin's own address; at most
 * {@value #PER_HOUR} per admin per hour (in memory, single instance, D25).
 */
@Service
@RequiredArgsConstructor
public class TestEmailService {

    static final int PER_HOUR = 5;

    private final EmailSender emailSender;
    private final MailProperties mailProperties;
    private final UserRepository userRepository;
    private final Cache<Long, Bucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(2))
            .maximumSize(1_000)
            .build();

    @Audited(action = "TEST_EMAIL_SENT", targetType = "PLATFORM_SETTINGS",
            details = "{delivered: #result.delivered(), provider: #result.provider()}")
    public TestEmailResultDto send() {
        Long userId = TenantContext.getUserId();
        if (!buckets.get(userId, k -> newBucket()).tryConsume(1)) {
            throw new BusinessException(ErrorCode.RATE_LIMITED, "At most %d test emails per hour. Try again later.".formatted(PER_HOUR));
        }
        User admin = userRepository.findById(userId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User not found"));
        String provider = mailProperties.provider().name();
        try {
            emailSender.send(new EmailMessage(admin.getEmail(), "PulsePort - Test email", """
                    Hello %s,

                    This is a test email from PulsePort. If you are reading it, email delivery works.

                    - PulsePort Team
                    """.formatted(admin.getFullName()), false));
            return new TestEmailResultDto(true, provider, BrevoApiEmailSender.mask(admin.getEmail()), null);
        } catch (EmailDeliveryException e) {
            return new TestEmailResultDto(false, provider, null, redact(e.getMessage()));
        }
    }

    /** Clears all buckets. Used by tests that share one application context. */
    public void reset() {
        buckets.invalidateAll();
    }

    /** Provider messages never carry the key; this is a second line of defence. */
    private String redact(String reason) {
        String key = mailProperties.brevo().apiKey();
        String text = reason == null ? "Unknown error" : reason;
        return key == null || key.isBlank() ? text : text.replace(key, "[redacted]");
    }

    private static Bucket newBucket() {
        return Bucket.builder().addLimit(Bandwidth.classic(PER_HOUR, Refill.intervally(PER_HOUR, Duration.ofHours(1)))).build();
    }
}
