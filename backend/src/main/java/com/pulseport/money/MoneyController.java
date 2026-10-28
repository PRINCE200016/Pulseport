package com.pulseport.money;

import com.pulseport.common.ApiResponse;
import com.pulseport.money.dto.MoneyDtos.Dashboard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.YearMonth;

@RestController
@RequestMapping("/api/v1/owner/money")
@RequiredArgsConstructor
@Tag(name = "Owner - money", description = "Money dashboard and its Excel download (M7.10, feature MONEY_DASHBOARD)")
public class MoneyController {

    private static final String GATE = " Needs MONEY_DASHBOARD on the gym's plan (else 403 FEATURE_NOT_IN_PLAN).";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final MoneyService moneyService;

    @GetMapping
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Money dashboard",
            description = "month as YYYY-MM (default and at most this month); branchId narrows to one branch (another gym's is 404). "
                    + "Collected per day (up to today) and over the last 6 months, per branch, best-selling plans, average per active "
                    + "member, change against last month (to the same day while the month runs) and renewals due in the next 30 days "
                    + "at plan prices. Amounts are as recorded on memberships and PT packages, by the day recorded (D54). D83: expenses and "
                    + "profit (collected - expenses) per month, per branch and by category; payrollSalaryDue is information only, "
                    + "never subtracted." + GATE)
    public ApiResponse<Dashboard> dashboard(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                                            @RequestParam(required = false) Long branchId) {
        return ApiResponse.success(moneyService.dashboard(month, branchId));
    }

    @GetMapping("/export")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Download the money dashboard (XLSX)",
            description = "Summary, daily, months, branches (with expenses and profit), plans, renewals-due and expenses (D83) sheets. Audited (MONEY_DASHBOARD_EXPORTED)." + GATE)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "The dashboard file",
            content = @Content(mediaType = XLSX, schema = @Schema(type = "string", format = "binary")))
    public void export(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                       @RequestParam(required = false) Long branchId, HttpServletResponse response) throws IOException {
        MoneyService.MoneyExport export = moneyService.prepareExport(month, branchId);
        response.setContentType(XLSX);
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(export.fileName()).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        MoneyWorkbook.write(export, response.getOutputStream());
        response.flushBuffer();
    }
}
