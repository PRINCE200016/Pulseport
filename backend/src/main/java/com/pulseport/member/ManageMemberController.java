package com.pulseport.member;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.member.dto.CreateMemberRequest;
import com.pulseport.member.dto.MemberDetailDto;
import com.pulseport.member.dto.MemberListItemDto;
import com.pulseport.member.dto.MemberStatusRequest;
import com.pulseport.member.dto.UpdateMemberRequest;
import com.pulseport.health.StaffHealthService;
import com.pulseport.health.WorkoutInsightService;
import com.pulseport.health.dto.MemberHealthDto;
import com.pulseport.health.dto.WorkoutInsightDtos.BalanceDto;
import com.pulseport.membership.MembershipRenewalService;
import com.pulseport.membership.MembershipService;
import com.pulseport.membership.MembershipState;
import com.pulseport.membership.dto.AssignMembershipRequest;
import com.pulseport.membership.dto.MembershipDto;
import com.pulseport.membership.dto.RenewSameRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/manage/members")
@RequiredArgsConstructor
@Tag(name = "Manage - members", description = "Members and their memberships (Gym Owner: all branches; Branch Admin: own branch)")
public class ManageMemberController {

    private final MemberManagementService memberManagementService;
    private final MemberCreationService memberCreationService;
    private final MembershipService membershipService;
    private final MembershipRenewalService membershipRenewalService;
    private final StaffHealthService staffHealthService;
    private final WorkoutInsightService workoutInsightService;

    @GetMapping
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "List members",
            description = "Approved members (ACTIVE and INACTIVE). Filters: status, branchId (Gym Owner only; a Branch Admin "
                    + "always gets their own branch), membershipState=ACTIVE|EXPIRING|EXPIRED (coverage today), search (name, "
                    + "member code, email or phone). Sort: fullName, userCode, createdAt, approvedAt, id.")
    public ApiResponse<PageResponse<MemberListItemDto>> list(
            @RequestParam(required = false) MemberStatusRequest.Status status,
            @RequestParam(required = false) Long branchId,
            @RequestParam(required = false) MembershipState membershipState,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "fullName", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.success(memberManagementService.list(status, branchId, membershipState, search, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Add a member",
            description = "Creates an ACTIVE member with a member code in an active branch (Gym Owner: branchId required; "
                    + "Branch Admin: own branch, another branch is 404) and emails a set-password link. The first "
                    + "membership is required (D65) and follows the assign rules. 409 DUPLICATE on email (any account); 409 "
                    + "PHONE_IN_USE when another member of this gym has the phone, with data {members, inOtherBranch}: repeat "
                    + "with confirmDuplicatePhone true (D68); 422 PLAN_LIMIT_REACHED when the gym's member limit is reached.")
    public ApiResponse<MemberDetailDto> create(@Valid @RequestBody CreateMemberRequest request) {
        return ApiResponse.success(memberCreationService.create(request), "Member added");
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Member detail", description = "Account, profile and coverage today. 404 outside the caller's scope.")
    public ApiResponse<MemberDetailDto> get(@PathVariable Long id) {
        return ApiResponse.success(memberManagementService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Update basic member details",
            description = "Full name, phone, gender, date of birth and emergency contact. The sign-in email cannot change. "
                    + "A new phone another member of this gym has is 409 PHONE_IN_USE until repeated with confirmDuplicatePhone true (D68).")
    public ApiResponse<MemberDetailDto> update(@PathVariable Long id, @Valid @RequestBody UpdateMemberRequest request) {
        return ApiResponse.success(memberManagementService.update(id, request), "Member updated");
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Activate or deactivate a member",
            description = "Deactivating signs the member out at once. Reactivating counts against the gym's member limit "
                    + "(422 PLAN_LIMIT_REACHED).")
    public ApiResponse<MemberDetailDto> changeStatus(@PathVariable Long id, @Valid @RequestBody MemberStatusRequest request) {
        return ApiResponse.success(memberManagementService.changeStatus(id, request.status()), "Member status updated");
    }

    @GetMapping("/{id}/health")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Member activity",
            description = "Daily series (steps, water, calories, workout minutes), averages, the 10 most recent workouts and the "
                    + "weight trend for from..to (default the last 30 days, at most 92). Sleep only as an average (D14). Scope is "
                    + "the member's current branch (D5).")
    public ApiResponse<MemberHealthDto> health(@PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.success(staffHealthService.health(id, from, to));
    }

    @GetMapping("/{id}/workouts/balance")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Member's body-part balance",
            description = "The member's balance over the last 7 or 30 days (default 30), as the member sees it (D92). Scope is the "
                    + "member's current branch (D5); out of scope is 404.")
    public ApiResponse<BalanceDto> workoutBalance(@PathVariable Long id, @RequestParam(required = false) Integer days) {
        return ApiResponse.success(workoutInsightService.memberBalance(id, days));
    }

    @GetMapping("/{id}/memberships")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Membership history", description = "Newest first, including cancelled memberships.")
    public ApiResponse<List<MembershipDto>> memberships(@PathVariable Long id) {
        return ApiResponse.success(membershipService.history(id));
    }

    @PostMapping("/{id}/memberships")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Assign or renew a membership",
            description = "By default starts the day after the member's paid-up coverage ends (renewal), or today if none. "
                    + "An explicit startDate must not overlap an active membership.")
    public ApiResponse<MembershipDto> assign(@PathVariable Long id, @Valid @RequestBody AssignMembershipRequest request) {
        return ApiResponse.success(membershipService.assign(id, request), "Membership saved");
    }

    @GetMapping("/{id}/memberships/renew-same/preview")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Preview a renewal on the same plan",
            description = "D66: what POST .../renew-same would do now (plan, current price, start and end date), without saving. "
                    + "Same errors as the renewal: 404 out of scope, 422 no earlier membership / plan no longer offered / member "
                    + "not ACTIVE, 400 (fieldErrors planId) when the plan is only valid at another branch.")
    public ApiResponse<MembershipRenewalService.Preview> renewSamePreview(@PathVariable Long id) {
        return ApiResponse.success(membershipRenewalService.preview(id));
    }

    @PostMapping("/{id}/memberships/renew-same")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Renew on the same plan",
            description = "D66: the plan of the member's latest non-cancelled membership, from the day after the paid-up coverage "
                    + "ends (today if lapsed), at the plan's current price unless amount is given. 422 INVALID_STATUS_TRANSITION "
                    + "when there is no earlier membership or its plan is no longer offered; otherwise the assign rules apply.")
    public ApiResponse<MembershipDto> renewSame(@PathVariable Long id, @Valid @RequestBody(required = false) RenewSameRequest request) {
        return ApiResponse.success(membershipRenewalService.renewSame(id, request), "Membership renewed");
    }
}
