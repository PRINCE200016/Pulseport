package com.pulseport.buddy;

import com.pulseport.buddy.dto.BuddyTemplateDto;
import com.pulseport.buddy.dto.BuddyTemplateRequest;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.member.BuddyLanguage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/platform/buddy-templates")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform - buddy templates", description = "Pre-written Pulse Buddy messages used without AI calls")
public class PlatformBuddyTemplateController {

    private final BuddyTemplateService buddyTemplateService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "List buddy templates",
            description = "Paginated (size up to 100). Optional filters: category, language, active. Sort by id, category, "
                    + "language, conditionKey, active, createdAt or updatedAt.")
    public ApiResponse<PageResponse<BuddyTemplateDto>> list(
            @RequestParam(required = false) BuddyCategory category,
            @RequestParam(required = false) BuddyLanguage language,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return ApiResponse.success(buddyTemplateService.list(category, language, active, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Get a buddy template", description = "404 NOT_FOUND for an unknown id.")
    public ApiResponse<BuddyTemplateDto> get(@PathVariable Long id) {
        return ApiResponse.success(buddyTemplateService.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Create a buddy template",
            description = "Category, language, condition (default ANY) and text of up to 500 characters. Allowed placeholders: "
                    + "{buddy_name}, {streak}, {days}, {steps}; anything else is 400 VALIDATION_ERROR.")
    public ApiResponse<BuddyTemplateDto> create(@Valid @RequestBody BuddyTemplateRequest request) {
        return ApiResponse.success(buddyTemplateService.create(request), "Template created");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Update a buddy template",
            description = "Same fields as create; active=false deactivates the template (it is no longer picked).")
    public ApiResponse<BuddyTemplateDto> update(@PathVariable Long id, @Valid @RequestBody BuddyTemplateRequest request) {
        return ApiResponse.success(buddyTemplateService.update(id, request), "Template updated");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Delete a buddy template", description = "Removes it for good; nothing references templates.")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        buddyTemplateService.delete(id);
        return ApiResponse.success(null, "Template deleted");
    }
}
