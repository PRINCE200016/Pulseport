package com.pulseport.buddy;

import com.pulseport.buddy.dto.BuddyTemplateDto;
import com.pulseport.buddy.dto.BuddyTemplateRequest;
import com.pulseport.common.ApiResponse;
import com.pulseport.member.BuddyLanguage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/platform/buddy-templates")
@RequiredArgsConstructor
@Tag(name = "Platform - Buddy templates", description = "Pulse Buddy messages used without AI (M5.2)")
public class PlatformBuddyTemplateController {

    private final BuddyTemplateService templateService;

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "List Buddy templates",
            description = "Every template, active and inactive, by category, language and id; optional filters.")
    public ApiResponse<List<BuddyTemplateDto>> list(@RequestParam(required = false) BuddyTemplateCategory category,
                                                    @RequestParam(required = false) BuddyLanguage language) {
        return ApiResponse.success(templateService.all(category, language));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Create a Buddy template",
            description = "conditionKey must belong to the category (ANY by default); placeholders: {buddy} {name} {steps} "
                    + "{sleep} {water} {streak} {days} {workouts} {minutes}.")
    public ApiResponse<BuddyTemplateDto> create(@Valid @RequestBody BuddyTemplateRequest request) {
        return ApiResponse.success(templateService.create(request), "Template created");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Update a Buddy template", description = "Same rules as create; active null keeps the current value.")
    public ApiResponse<BuddyTemplateDto> update(@PathVariable Long id, @Valid @RequestBody BuddyTemplateRequest request) {
        return ApiResponse.success(templateService.update(id, request), "Template updated");
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    @Operation(summary = "Delete a Buddy template",
            description = "Removes it for good. A category without templates falls back to a built-in English line.")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        templateService.delete(id);
        return ApiResponse.success(null, "Template deleted");
    }
}
