package com.pulseport.jobs;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
@RequestMapping("/api/v1/internal/jobs")
@Tag(name = "Internal Jobs", description = "Internal jobs triggered by external scheduler")
public class InternalJobController {

    private final DailyJobService dailyJobService;
    private final String cronSecret;

    public InternalJobController(DailyJobService dailyJobService,
                                 @Value("${app.cron.secret}") String cronSecret) {
        this.dailyJobService = dailyJobService;
        this.cronSecret = cronSecret;
    }

    @PostMapping("/daily")
    @org.springframework.security.access.prepost.PreAuthorize("permitAll()")
    @Operation(summary = "Execute daily scheduled tasks",
               description = "Triggered daily via external cron service with secret X-Cron-Key header")
    public ResponseEntity<ApiResponse<DailyJobService.DailyJobResult>> triggerDailyJob(
            // Documented as the cronKey security scheme (OpenApiConfig), so Swagger UI's Authorize sets it
            @Parameter(hidden = true)
            @RequestHeader(value = "X-Cron-Key", required = false) String cronKey) {

        if (cronKey == null || !isValidCronKey(cronKey)) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Invalid cron key");
        }

        DailyJobService.DailyJobResult result = dailyJobService.runDailyJob();
        String message = result.alreadyRan()
                ? "Daily job already ran for " + result.runDate()
                : result.status() == JobRunStatus.SUCCESS ? "Daily job completed" : "Daily job completed with failures";
        return ResponseEntity.ok(ApiResponse.success(result, message));
    }

    private boolean isValidCronKey(String providedKey) {
        if (cronSecret == null) {
            return false;
        }
        byte[] a = providedKey.getBytes(StandardCharsets.UTF_8);
        byte[] b = cronSecret.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }
}
