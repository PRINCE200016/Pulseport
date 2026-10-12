package com.pulseport.platform;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.platform.dto.PlatformSettingsDto;
import com.pulseport.platform.dto.TestEmailResultDto;
import com.pulseport.platform.dto.UpdatePlatformSettingsRequest;
import com.pulseport.report.PosterContent;
import com.pulseport.report.QrCodeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/platform/settings")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform - settings", description = "Grace and retention settings; gym registration QR")
public class PlatformSettingsController {

    private final PlatformSettingsService platformSettingsService;
    private final QrCodeService qrCodeService;
    private final TestEmailService testEmailService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Get platform settings, including the gym registration URL")
    public ApiResponse<PlatformSettingsDto> get() {
        return ApiResponse.success(platformSettingsService.get());
    }

    @PutMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Update grace and retention settings",
            description = "gracePeriodDays 0-30, deletionRetentionDays 30-365, chatRetentionDays 1-30 (BR-18). "
                    + "A new grace period applies to subscriptions recorded afterwards.")
    public ApiResponse<PlatformSettingsDto> update(@Valid @RequestBody UpdatePlatformSettingsRequest request) {
        return ApiResponse.success(platformSettingsService.update(request), "Settings updated");
    }

    @PostMapping("/test-email")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Send a test email to yourself",
            description = "Sends a short email synchronously to the calling admin's own address through the configured "
                    + "provider. Returns delivered=true with the masked recipient, or delivered=false with the provider's "
                    + "reason (never the API key). 429 RATE_LIMITED after 5 per hour per admin.")
    public ApiResponse<TestEmailResultDto> testEmail() {
        TestEmailResultDto result = testEmailService.send();
        return ApiResponse.success(result, result.delivered() ? "Test email sent" : "Test email not delivered");
    }

    @GetMapping("/registration-qr")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Download the fixed gym registration QR",
            description = "format=png (default) returns the QR image; format=pdf returns a printable A4 poster.")
    public ResponseEntity<byte[]> registrationQr(@RequestParam(defaultValue = "png") String format) {
        String url = platformSettingsService.registrationUrl();
        return switch (format.toLowerCase()) {
            case "png" -> file(qrCodeService.png(url, QrCodeService.DEFAULT_PNG_SIZE),
                    MediaType.IMAGE_PNG, "pulseport-gym-registration-qr.png");
            case "pdf" -> file(qrCodeService.poster(new PosterContent(
                            "Scan to register your gym",
                            "अपना जिम रजिस्टर करने के लिए स्कैन करें",
                            "Run your members, branches and renewals on PulsePort", url,
                            List.of("Scan the QR code with your phone camera.",
                                    "Fill in your gym, first branch and owner details.",
                                    "Wait for approval. You will receive an email when your gym is active."))),
                    MediaType.APPLICATION_PDF, "pulseport-gym-registration-poster.pdf");
            default -> throw new BusinessException(ErrorCode.VALIDATION_ERROR, "format must be png or pdf",
                    List.of(new ApiResponse.FieldErrorItem("format", "Must be png or pdf")));
        };
    }

    private static ResponseEntity<byte[]> file(byte[] body, MediaType type, String filename) {
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(body);
    }
}
