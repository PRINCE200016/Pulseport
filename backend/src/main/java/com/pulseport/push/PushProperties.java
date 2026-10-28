package com.pulseport.push;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Push notifications (D85). Web Push is on when both VAPID keys are set; FCM (the Android app) is on
 * when the service account is set. Without them the app starts normally and nothing is pushed.
 *
 * @param vapidPublicKey     base64url uncompressed P-256 point (65 bytes), given to browsers
 * @param vapidPrivateKey    base64url P-256 private scalar (32 bytes); never logged
 * @param vapidSubject       mailto: or https: contact sent to push services
 * @param fcmServiceAccount  base64 of the Firebase service-account JSON file; never logged
 * @param fcmProjectId       Firebase project id; defaults to the service account's project_id
 * @param fcmBaseUrl         FCM HTTP v1 base URL (tests point it at a stub)
 * @param timeout            connect and read timeout for push requests
 * @param allowInsecureEndpoints tests only: accept http and local Web Push endpoints (else https to a public host)
 */
@ConfigurationProperties(prefix = "pulseport.push")
public record PushProperties(
        String vapidPublicKey,
        String vapidPrivateKey,
        String vapidSubject,
        String fcmServiceAccount,
        String fcmProjectId,
        String fcmBaseUrl,
        Duration timeout,
        Boolean allowInsecureEndpoints
) {
    public PushProperties {
        if (vapidSubject == null || vapidSubject.isBlank()) vapidSubject = "mailto:support@syno.app";
        if (fcmBaseUrl == null || fcmBaseUrl.isBlank()) fcmBaseUrl = "https://fcm.googleapis.com";
        if (timeout == null) timeout = Duration.ofSeconds(10);
        if (allowInsecureEndpoints == null) allowInsecureEndpoints = false;
    }

    public boolean webEnabled() {
        return vapidPublicKey != null && !vapidPublicKey.isBlank() && vapidPrivateKey != null && !vapidPrivateKey.isBlank();
    }

    public boolean fcmEnabled() {
        return fcmServiceAccount != null && !fcmServiceAccount.isBlank();
    }

    /** Leaves the secrets out, so logging the properties by accident never prints a key. */
    @Override
    public String toString() {
        return "PushProperties[web=" + webEnabled() + ", fcm=" + fcmEnabled() + ", fcmProjectId=" + fcmProjectId + "]";
    }
}
