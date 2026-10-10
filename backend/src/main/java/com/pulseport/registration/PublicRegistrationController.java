package com.pulseport.registration;

import com.pulseport.common.ApiResponse;
import com.pulseport.registration.dto.GymRegistrationRequest;
import com.pulseport.registration.dto.GymRegistrationResponse;
import com.pulseport.registration.dto.PublicPlanDto;
import com.pulseport.registration.dto.RegistrationLinkResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
@Tag(name = "Public registration", description = "Unauthenticated endpoints opened from QR codes and the landing page")
public class PublicRegistrationController {

    private final GymRegistrationService gymRegistrationService;

    @GetMapping("/gym-registration/{token}")
    @PreAuthorize("permitAll()")
    @Operation(summary = "Validate the platform gym registration link",
            description = "Returns valid=true for the current platform registration token; 404 NOT_FOUND otherwise.")
    public ApiResponse<RegistrationLinkResponse> validateGymRegistrationLink(@PathVariable String token) {
        gymRegistrationService.validateToken(token);
        return ApiResponse.success(new RegistrationLinkResponse(true));
    }

    @PostMapping("/gym-registration/{token}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Register a gym, its first branch and the owner account",
            description = "Everything is created with status PENDING until the Platform Admin approves. "
                    + "Rate limited to 5 registrations per hour per IP.")
    public ApiResponse<GymRegistrationResponse> registerGym(@PathVariable String token,
                                                            @Valid @RequestBody GymRegistrationRequest request) {
        return ApiResponse.success(gymRegistrationService.register(token, request),
                "Registration submitted. You will receive an email once it is approved.");
    }

    @GetMapping("/subscription-plans")
    @PreAuthorize("permitAll()")
    @Operation(summary = "List active subscription plans for the landing page")
    public ApiResponse<List<PublicPlanDto>> subscriptionPlans() {
        return ApiResponse.success(gymRegistrationService.activePlans());
    }
}
