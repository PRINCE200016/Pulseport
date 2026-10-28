package com.pulseport.push.dto;

import com.pulseport.push.PushSubscription;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Push notifications (D85). */
public final class PushDtos {

    private PushDtos() {}

    /** vapidPublicKey: base64url, for PushManager.subscribe applicationServerKey; null when Web Push is off. */
    @Schema(name = "PushConfigDto")
    public record ConfigDto(boolean webEnabled, String vapidPublicKey, boolean fcmEnabled) {}

    /** token: the Web Push endpoint URL (WEB) or the FCM registration token (FCM); p256dh and auth are WEB only. */
    @Schema(name = "PushSubscribeRequest")
    public record SubscribeRequest(@NotNull PushSubscription.Kind kind, @NotBlank @Size(max = 1000) String token,
                                   @Size(max = 200) String p256dh, @Size(max = 100) String auth) {}

    @Schema(name = "PushUnsubscribeRequest")
    public record UnsubscribeRequest(@NotNull PushSubscription.Kind kind, @NotBlank @Size(max = 1000) String token) {}

    @Schema(name = "PushSubscriptionDto")
    public record SubscriptionDto(Long id, PushSubscription.Kind kind) {}
}
