package com.pulseport.gym;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.gym.dto.BranchDto;
import com.pulseport.gym.dto.BranchLocationRequest;
import com.pulseport.gym.dto.BranchRequest;
import com.pulseport.gym.dto.BranchSettingsRequest;
import com.pulseport.gym.dto.BranchStatusRequest;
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
@RequestMapping("/api/v1/owner/branches")
@RequiredArgsConstructor
@Tag(name = "Owner - branches", description = "Branches of the Gym Owner's gym")
public class OwnerBranchController {

    private final BranchService branchService;

    @GetMapping
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "List my branches", description = "Paginated (size up to 100). Optional filter: status=ACTIVE|INACTIVE.")
    public ApiResponse<PageResponse<BranchDto>> list(
            @RequestParam(required = false) BranchStatus status,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.success(branchService.list(status, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Add a branch",
            description = "Issues the branch code (D16) and a fixed member QR token. 422 PLAN_LIMIT_REACHED when the gym "
                    + "already has as many active branches as its plan allows.")
    public ApiResponse<BranchDto> create(@Valid @RequestBody BranchRequest request) {
        return ApiResponse.success(branchService.create(request), "Branch created");
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Branch detail", description = "404 if the branch belongs to another gym.")
    public ApiResponse<BranchDto> get(@PathVariable Long id) {
        return ApiResponse.success(branchService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Update a branch", description = "Name, address, city and phone.")
    public ApiResponse<BranchDto> update(@PathVariable Long id, @Valid @RequestBody BranchRequest request) {
        return ApiResponse.success(branchService.update(id, request), "Branch updated");
    }

    @PutMapping("/{id}/location")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Set the branch location for directions",
            description = "D52. latitude and longitude together (e.g. from the owner's phone at the gym) and/or a Google "
                    + "Maps link; without coordinates, those written in the link are used. All empty clears the location. "
                    + "The gym welcome page's Directions button navigates to it. D69: geofenceEnabled and geofenceRadiusM (50 to "
                    + "1000 m) set the punch-in area, kept when null; turning it on without coordinates is 422 BRANCH_LOCATION_MISSING, "
                    + "and clearing the location turns it off.")
    public ApiResponse<BranchDto> updateLocation(@PathVariable Long id, @Valid @RequestBody BranchLocationRequest request) {
        return ApiResponse.success(branchService.updateLocation(id, request), "Branch location updated");
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Activate or deactivate a branch",
            description = "Deactivating locks the branch's admins and members out (BRANCH_INACTIVE) on their next request. "
                    + "Reactivating counts against the plan's branch limit (422 PLAN_LIMIT_REACHED).")
    public ApiResponse<BranchDto> changeStatus(@PathVariable Long id, @Valid @RequestBody BranchStatusRequest request) {
        return ApiResponse.success(branchService.changeStatus(id, request.status()), "Branch status updated");
    }

    @PatchMapping("/{id}/settings")
    @PreAuthorize("hasRole('GYM_OWNER')")
    @Operation(summary = "Branch settings", description = "Switch attendance on or off for the branch.")
    public ApiResponse<BranchDto> updateSettings(@PathVariable Long id, @Valid @RequestBody BranchSettingsRequest request) {
        return ApiResponse.success(branchService.updateSettings(id, request.attendanceEnabled()), "Branch settings updated");
    }
}
