package com.pulseport.branding;

import com.pulseport.branding.dto.GymPageDto;
import com.pulseport.branding.dto.GymPageRequest;
import com.pulseport.branding.dto.PhotoCaptionRequest;
import com.pulseport.branding.dto.PhotoOrderRequest;
import com.pulseport.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/owner/gym-page")
@RequiredArgsConstructor
@Tag(name = "Owner - gym page", description = "The welcome page members see when they scan a branch QR (add-on W1)")
public class OwnerGymPageController {

    private final GymPageService gymPageService;

    @GetMapping
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "My gym welcome page",
            description = "Everything the page shows: tagline, about, welcome message, facilities, opening hours, WhatsApp, "
                    + "Instagram, website, offer, whether prices are shown, and the photos in order. Empty until first saved.")
    public ApiResponse<GymPageDto> get() {
        return ApiResponse.success(gymPageService.get());
    }

    @PutMapping
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Save my gym welcome page",
            description = "Replaces all text fields (blank clears one). facilities: codes from CARDIO, STRENGTH, FUNCTIONAL, "
                    + "PERSONAL_TRAINING, GROUP_CLASSES, YOGA, ZUMBA, NUTRITION, STEAM_SAUNA, AIR_CONDITIONED, LOCKERS, SHOWERS, "
                    + "PARKING, WOMEN_FRIENDLY. openingHours: empty or all seven days MON-SUN, each closed or HH:mm opens/closes "
                    + "with closes after opens. An offer past offerEndsOn is no longer shown. Audited (GYM_PAGE_UPDATED).")
    public ApiResponse<GymPageDto> update(@Valid @RequestBody GymPageRequest request) {
        return ApiResponse.success(gymPageService.update(request).page(), "Gym page saved");
    }

    @PostMapping(path = "/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Add a photo",
            description = "Multipart field 'file' (PNG, JPEG or WebP by content, at most 1 MB) and optional 'caption' (80). "
                    + "At most 6 photos (400 VALIDATION_ERROR). Stored in Cloudinary, shrunk to fit 1600 x 1600; 503 "
                    + "STORAGE_UNAVAILABLE when image storage is not configured or not answering. Audited.")
    public ApiResponse<GymPageDto> addPhoto(@RequestPart(value = "file", required = false) MultipartFile file,
                                           @RequestParam(value = "caption", required = false) String caption) {
        return ApiResponse.success(gymPageService.addPhoto(file, caption).page(), "Photo added");
    }

    @PatchMapping("/photos/{id}")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Change a photo's caption", description = "Blank removes it. Another gym's photo is 404.")
    public ApiResponse<GymPageDto> caption(@PathVariable Long id, @Valid @RequestBody PhotoCaptionRequest request) {
        return ApiResponse.success(gymPageService.caption(id, request.caption()).page(), "Caption saved");
    }

    @PutMapping("/photos/order")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Reorder the photos", description = "photoIds: every photo of the gym exactly once, first shown first.")
    public ApiResponse<GymPageDto> reorder(@Valid @RequestBody PhotoOrderRequest request) {
        return ApiResponse.success(gymPageService.reorder(request.photoIds()).page(), "Order saved");
    }

    @DeleteMapping("/photos/{id}")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Remove a photo", description = "Also deletes the image from storage. Another gym's photo is 404. Audited.")
    public ApiResponse<GymPageDto> removePhoto(@PathVariable Long id) {
        return ApiResponse.success(gymPageService.removePhoto(id).page(), "Photo removed");
    }
}
