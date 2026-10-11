package com.pulseport.gym;

import com.pulseport.common.ApiResponse;
import com.pulseport.gym.dto.GymProfileDto;
import com.pulseport.gym.dto.UpdateGymProfileRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/owner/gym")
@RequiredArgsConstructor
@Tag(name = "Owner - gym", description = "The Gym Owner's gym profile")
public class OwnerGymController {

    private final OwnerGymService ownerGymService;

    @GetMapping
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "My gym profile", description = "Always the caller's own gym.")
    public ApiResponse<GymProfileDto> get() {
        return ApiResponse.success(ownerGymService.get());
    }

    @PutMapping
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Update my gym profile",
            description = "Name, owner name, contact email and phone, address, city and state. Gym code, status and "
                    + "timezone cannot be changed. The owner's sign-in email is not affected.")
    public ApiResponse<GymProfileDto> update(@Valid @RequestBody UpdateGymProfileRequest request) {
        return ApiResponse.success(ownerGymService.update(request), "Gym profile updated");
    }
}
