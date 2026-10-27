package com.pulseport.gym;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.gym.dto.BranchAdminDto;
import com.pulseport.gym.dto.BranchAdminStatusRequest;
import com.pulseport.gym.dto.CreateBranchAdminRequest;
import com.pulseport.gym.dto.UpdateBranchAdminRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/owner/branch-admins")
@RequiredArgsConstructor
@Tag(name = "Owner - branch admins", description = "Branch Admin accounts of the Gym Owner's gym")
public class OwnerBranchAdminController {

    private final BranchAdminService branchAdminService;

    @GetMapping
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "List Branch Admins",
            description = "Paginated (size up to 100). Optional filters: branchId, status=ACTIVE|INACTIVE.")
    public ApiResponse<PageResponse<BranchAdminDto>> list(
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) BranchAdminStatusRequest.Status status,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.success(branchAdminService.list(branchId, status, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Add a Branch Admin",
            description = "Creates the account for an active branch of the caller's gym with a staff ID (D80) and a temporary "
                    + "password, returned once as temporaryPassword and also emailed when an email is given (email is optional); "
                    + "the admin signs in with the staff ID, email or phone and must change it at first sign-in. 409 DUPLICATE "
                    + "if the email is already registered.")
    public ApiResponse<BranchAdminDto> create(@Valid @RequestBody CreateBranchAdminRequest request) {
        return ApiResponse.success(branchAdminService.create(request), "Branch Admin created. Share the staff ID and password now.");
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Branch Admin detail", description = "404 if the admin belongs to another gym.")
    public ApiResponse<BranchAdminDto> get(@PathVariable Long id) {
        return ApiResponse.success(branchAdminService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Update a Branch Admin",
            description = "Full name, phone and branch. Moving the admin to another active branch signs them out everywhere.")
    public ApiResponse<BranchAdminDto> update(@PathVariable Long id, @Valid @RequestBody UpdateBranchAdminRequest request) {
        return ApiResponse.success(branchAdminService.update(id, request), "Branch Admin updated");
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Enable or disable a Branch Admin",
            description = "Disabling signs the admin out everywhere; existing tokens stop working on the next request.")
    public ApiResponse<BranchAdminDto> changeStatus(@PathVariable Long id, @Valid @RequestBody BranchAdminStatusRequest request) {
        return ApiResponse.success(branchAdminService.changeStatus(id, request.status()), "Branch Admin status updated");
    }

    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Reset a Branch Admin's password",
            description = "A new temporary password, returned once as temporaryPassword (D80) and emailed when the admin has an "
                    + "email; requires a change at the next sign-in and signs the admin out everywhere. Audited.")
    public ApiResponse<BranchAdminDto> resetPassword(@PathVariable Long id) {
        return ApiResponse.success(branchAdminService.resetPassword(id), "Password reset. Share the new password now; it is not shown again.");
    }
}
