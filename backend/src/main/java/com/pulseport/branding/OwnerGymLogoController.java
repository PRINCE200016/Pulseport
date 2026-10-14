package com.pulseport.branding;

import com.pulseport.common.ApiResponse;
import com.pulseport.gym.dto.GymProfileDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/owner/gym/logo")
@RequiredArgsConstructor
@Tag(name = "Owner - gym", description = "The Gym Owner's gym profile")
public class OwnerGymLogoController {

    private final GymLogoService gymLogoService;

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Upload or replace the gym logo",
            description = "Multipart field 'file': PNG, JPEG or WebP (checked from the file's content; SVG is refused), at most "
                    + "1 MB. Stored in Cloudinary and shrunk to fit 512 x 512; the gym keeps only the HTTPS URL, which "
                    + "/auth/me returns to every user of the gym for the app header. 400 VALIDATION_ERROR on a wrong type or "
                    + "size; 503 STORAGE_UNAVAILABLE when image storage is not configured or does not answer. Audited.")
    public ApiResponse<GymProfileDto> upload(@RequestPart(value = "file", required = false) MultipartFile file) {
        return ApiResponse.success(gymLogoService.upload(file), "Logo updated");
    }

    @DeleteMapping
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Remove the gym logo",
            description = "The app header shows the PulsePort brand again. Idempotent. Audited.")
    public ApiResponse<GymProfileDto> remove() {
        return ApiResponse.success(gymLogoService.remove(), "Logo removed");
    }
}
