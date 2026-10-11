package com.pulseport.notification;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.notification.dto.AnnouncementDto;
import com.pulseport.notification.dto.CreateAnnouncementRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Announcements", description = "Branch and gym-wide announcements (staff post, members read)")
public class AnnouncementController {

    private final AnnouncementService announcementService;

    @GetMapping("/manage/announcements")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "List announcements",
            description = "Newest first, expired ones included (active=false). Gym Owner: all, or branchId to see one branch "
                    + "plus the gym-wide ones. Branch Admin: own branch plus the gym-wide ones (read-only).")
    public ApiResponse<PageResponse<AnnouncementDto>> list(@RequestParam(required = false) Long branchId,
                                                           @PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(announcementService.listForStaff(branchId, pageable));
    }

    @PostMapping("/manage/announcements")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Post an announcement",
            description = "Gym Owner: branchId, or none for every branch. Branch Admin: always their own branch (another "
                    + "branchId is 404). expiresAt defaults to 30 days, at most 90 days ahead. Active members addressed get "
                    + "an in-app ANNOUNCEMENT notification.")
    public ApiResponse<AnnouncementDto> create(@Valid @RequestBody CreateAnnouncementRequest request) {
        return ApiResponse.success(announcementService.create(request), "Announcement posted");
    }

    @DeleteMapping("/manage/announcements/{id}")
    @PreAuthorize("hasAnyRole('GYM_OWNER', 'BRANCH_ADMIN')")
    @Operation(summary = "Delete an announcement",
            description = "404 outside the caller's scope. A Branch Admin cannot delete a gym-wide announcement (403 FORBIDDEN).")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        announcementService.delete(id);
        return ApiResponse.success(null, "Announcement deleted");
    }

    @GetMapping("/me/announcements")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "My announcements", description = "Active announcements for the member's gym and current branch, newest first.")
    public ApiResponse<PageResponse<AnnouncementDto>> mine(@PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(announcementService.mine(pageable));
    }
}
