package com.pulseport.report;

import com.pulseport.audit.Audited;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.report.dto.MonthlyReportSettingDto;
import com.pulseport.security.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/owner/monthly-report")
@PreAuthorize("hasRole('GYM_OWNER')")
@RequiredArgsConstructor
@Tag(name = "Owner - monthly report", description = "The monthly report email to the Gym Owner (D84)")
public class MonthlyReportController {

    private final Settings settings;

    @GetMapping
    @Operation(summary = "Monthly report setting",
            description = "Whether the owner gets last month's report as a PDF by email on the 1st (default on), and the last "
                    + "month handled.")
    public ApiResponse<MonthlyReportSettingDto> get() {
        return ApiResponse.success(settings.get());
    }

    @PutMapping
    @Operation(summary = "Turn the monthly report on or off", description = "Audited (MONTHLY_REPORT_SETTING_CHANGED).")
    public ApiResponse<MonthlyReportSettingDto> update(@Valid @RequestBody MonthlyReportSettingDto.Request request) {
        return ApiResponse.success(settings.update(request.enabled()), "Monthly report setting saved");
    }

    @Service
    @RequiredArgsConstructor
    static class Settings {

        private final GymRepository gymRepository;

        @Transactional(readOnly = true)
        public MonthlyReportSettingDto get() {
            return dto(gym());
        }

        @Transactional
        @Audited(action = "MONTHLY_REPORT_SETTING_CHANGED", targetType = "GYM", details = "{enabled: #enabled}")
        public MonthlyReportSettingDto update(boolean enabled) {
            Gym gym = gym();
            gym.setMonthlyReportEnabled(enabled);
            return dto(gym);
        }

        private Gym gym() {
            return gymRepository.findById(TenantContext.getGymId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Gym not found"));
        }

        private static MonthlyReportSettingDto dto(Gym gym) {
            return new MonthlyReportSettingDto(Boolean.TRUE.equals(gym.getMonthlyReportEnabled()), gym.getMonthlyReportSentFor());
        }
    }
}
