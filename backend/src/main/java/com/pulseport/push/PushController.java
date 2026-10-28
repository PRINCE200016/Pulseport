package com.pulseport.push;

import com.pulseport.common.ApiResponse;
import com.pulseport.push.dto.PushDtos.ConfigDto;
import com.pulseport.push.dto.PushDtos.SubscribeRequest;
import com.pulseport.push.dto.PushDtos.SubscriptionDto;
import com.pulseport.push.dto.PushDtos.UnsubscribeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/push")
@RequiredArgsConstructor
@Tag(name = "Push notifications", description = "Browser (Web Push) and Android app (FCM) devices of the signed-in user (D85)")
public class PushController {

    private static final String PAYLOAD = " Pushed: renewal reminders, class spot confirmed and bookings cancelled, plan assigned and "
            + "approvals, as {title, body, type, link} (link: the in-app path to open; for FCM also in the data map).";

    private final PushService pushService;

    @GetMapping("/config")
    @Operation(summary = "Push configuration", description = "Whether Web Push and FCM are configured, and the VAPID public key for "
            + "PushManager.subscribe (null when Web Push is off).")
    public ApiResponse<ConfigDto> config() {
        return ApiResponse.success(pushService.config());
    }

    @PutMapping("/subscriptions")
    @Operation(summary = "Register this device",
            description = "kind WEB: token is the subscription endpoint (https) with p256dh and auth from its keys; kind FCM: "
                    + "token is the registration token. Idempotent; a token already registered moves to the caller. The newest 10 "
                    + "devices per user are kept." + PAYLOAD)
    public ApiResponse<SubscriptionDto> subscribe(@Valid @RequestBody SubscribeRequest request) {
        return ApiResponse.success(pushService.subscribe(request));
    }

    @DeleteMapping("/subscriptions")
    @Operation(summary = "Unregister this device", description = "Call on sign-out. Unknown tokens and other users' tokens are ignored.")
    public ApiResponse<Void> unsubscribe(@Valid @RequestBody UnsubscribeRequest request) {
        pushService.unsubscribe(request);
        return ApiResponse.success(null, "Device removed");
    }
}
