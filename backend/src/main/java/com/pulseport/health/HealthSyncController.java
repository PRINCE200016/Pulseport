package com.pulseport.health;

import com.pulseport.common.ApiResponse;
import com.pulseport.health.dto.HealthSyncDtos.DeviceDto;
import com.pulseport.health.dto.HealthSyncDtos.DeviceRequest;
import com.pulseport.health.dto.HealthSyncDtos.StatusDto;
import com.pulseport.health.dto.HealthSyncDtos.SyncRequest;
import com.pulseport.health.dto.HealthSyncDtos.SyncResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Health sync", description = "Steps, sleep, heart rate, calories, workouts and weight from the Android app (M7.12, feature HEALTH_SYNC)")
public class HealthSyncController {

    private static final String RULES = " Phone values fill only what the member has not typed; days outside the last 7 are skipped;"
            + " re-sending a day gives the same result. Needs HEALTH_SYNC on the gym's plan (else 403 FEATURE_NOT_IN_PLAN)"
            + " and health-data consent.";

    private final HealthSyncService service;

    @GetMapping("/me/health-sync")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Sync from phone: status", description = "Whether the plan includes it, whether a phone is set up, and the last sync.")
    public ApiResponse<StatusDto> status() {
        return ApiResponse.success(service.status());
    }

    @PostMapping("/me/health-sync/device")
    @PreAuthorize("hasRole('MEMBER')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Turn sync on for this phone",
            description = "Replaces any earlier phone. The token is returned once; the app stores it for the background job.")
    public ApiResponse<DeviceDto> enable(@Valid @RequestBody(required = false) DeviceRequest request) {
        return ApiResponse.success(service.enable(request), "Sync from phone is on");
    }

    @DeleteMapping("/me/health-sync/device")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Turn sync off", description = "The phone's token stops working. Synced values stay.")
    public ApiResponse<StatusDto> disable() {
        return ApiResponse.success(service.disable(), "Sync from phone is off");
    }

    @PostMapping("/me/health-sync")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Sync days from the phone (app open)", description = "422 when sync is off." + RULES)
    public ApiResponse<SyncResult> sync(@Valid @RequestBody SyncRequest request) {
        return ApiResponse.success(service.sync(request));
    }

    @PostMapping("/device/health-sync")
    @Operation(summary = "Sync days from the phone (background)",
            description = "Authenticated by the X-Device-Token header from POST /me/health-sync/device; 401 TOKEN_INVALID when"
                    + " sync was turned off." + RULES)
    public ApiResponse<SyncResult> deviceSync(@RequestHeader(value = "X-Device-Token", required = false) String token,
                                              @Valid @RequestBody SyncRequest request) {
        return ApiResponse.success(service.syncWithDevice(token, request));
    }
}
