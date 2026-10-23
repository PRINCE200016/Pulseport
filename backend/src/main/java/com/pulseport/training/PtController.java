package com.pulseport.training;

import com.pulseport.common.ApiResponse;
import com.pulseport.training.dto.TrainingDtos.MemberPackageDto;
import com.pulseport.training.dto.TrainingDtos.PackageDto;
import com.pulseport.training.dto.TrainingDtos.PackageRequest;
import com.pulseport.training.dto.TrainingDtos.SellRequest;
import com.pulseport.training.dto.TrainingDtos.SessionRequest;
import com.pulseport.training.dto.TrainingDtos.SummaryDto;
import com.pulseport.training.dto.TrainingDtos.TrainerDto;
import com.pulseport.training.dto.TrainingDtos.TrainerRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Personal training", description = "Trainers, PT packages, sales, sessions and trainer summary (M7.5, feature PERSONAL_TRAINING)")
public class PtController {

    private static final String GATE = " Needs PERSONAL_TRAINING on the gym's plan (else 403 FEATURE_NOT_IN_PLAN).";
    private static final String STAFF = "hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')";

    private final PtService ptService;

    @GetMapping("/manage/trainers")
    @PreAuthorize(STAFF)
    @Operation(summary = "List trainers", description = "Active first. Gym Owner: all, or one branch; Branch Admin: own branch." + GATE)
    public ApiResponse<List<TrainerDto>> trainers(@RequestParam(required = false) Long branchId) {
        return ApiResponse.success(ptService.trainers(branchId));
    }

    @PostMapping("/manage/trainers")
    @PreAuthorize(STAFF)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a trainer", description = "Gym Owner: branchId required. Branch Admin: own branch." + GATE)
    public ApiResponse<TrainerDto> createTrainer(@Valid @RequestBody TrainerRequest request) {
        return ApiResponse.success(ptService.createTrainer(request), "Trainer added");
    }

    @PutMapping("/manage/trainers/{id}")
    @PreAuthorize(STAFF)
    @Operation(summary = "Edit a trainer", description = "Name, phone, speciality, commission and active. 404 outside scope." + GATE)
    public ApiResponse<TrainerDto> updateTrainer(@PathVariable Long id, @Valid @RequestBody TrainerRequest request) {
        return ApiResponse.success(ptService.updateTrainer(id, request), "Trainer updated");
    }

    @GetMapping("/manage/pt-packages")
    @PreAuthorize(STAFF)
    @Operation(summary = "List PT packages", description = "Active first, gym-wide." + GATE)
    public ApiResponse<List<PackageDto>> packages() {
        return ApiResponse.success(ptService.packages());
    }

    @PostMapping("/owner/pt-packages")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a PT package", description = "Sessions 1-200, validity 1-365 days, price." + GATE)
    public ApiResponse<PackageDto> createPackage(@Valid @RequestBody PackageRequest request) {
        return ApiResponse.success(ptService.createPackage(request), "Package added");
    }

    @PutMapping("/owner/pt-packages/{id}")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Edit a PT package", description = "Changes apply to new sales only." + GATE)
    public ApiResponse<PackageDto> updatePackage(@PathVariable Long id, @Valid @RequestBody PackageRequest request) {
        return ApiResponse.success(ptService.updatePackage(id, request), "Package updated");
    }

    @GetMapping("/manage/members/{memberId}/pt-packages")
    @PreAuthorize(STAFF)
    @Operation(summary = "A member's PT packages", description = "Newest first, with sessions left." + GATE)
    public ApiResponse<List<MemberPackageDto>> memberPackages(@PathVariable Long memberId) {
        return ApiResponse.success(ptService.memberPackages(memberId));
    }

    @PostMapping("/manage/members/{memberId}/pt-packages")
    @PreAuthorize(STAFF)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Sell a PT package",
            description = "Amount defaults to the package price (collected at the gym); startDate to today (at most 30 days ago); "
                    + "validity from the package." + GATE)
    public ApiResponse<MemberPackageDto> sell(@PathVariable Long memberId, @Valid @RequestBody SellRequest request) {
        return ApiResponse.success(ptService.sell(memberId, request), "Package sold");
    }

    @PostMapping("/manage/member-pt-packages/{id}/sessions")
    @PreAuthorize(STAFF)
    @Operation(summary = "Log a PT session",
            description = "Date within the package dates, not in the future. 422 INVALID_STATUS_TRANSITION when no sessions are left." + GATE)
    public ApiResponse<MemberPackageDto> logSession(@PathVariable Long id, @Valid @RequestBody SessionRequest request) {
        return ApiResponse.success(ptService.logSession(id, request), "Session logged");
    }

    @GetMapping("/manage/trainers/summary")
    @PreAuthorize(STAFF)
    @Operation(summary = "Trainer summary for a month",
            description = "month as YYYY-MM (default this month): sessions taken, packages sold with each trainer, sales and "
                    + "commission. Branch Admin: own branch." + GATE)
    public ApiResponse<SummaryDto> summary(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                                           @RequestParam(required = false) Long branchId) {
        return ApiResponse.success(ptService.summary(month, branchId));
    }

    @GetMapping("/me/pt-packages")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My PT packages", description = "Sessions left per package; empty when the gym has no personal training.")
    public ApiResponse<List<MemberPackageDto>> mine() {
        return ApiResponse.success(ptService.mine());
    }
}
