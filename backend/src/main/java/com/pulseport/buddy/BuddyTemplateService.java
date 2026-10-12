package com.pulseport.buddy;

import com.pulseport.audit.Audited;
import com.pulseport.buddy.dto.BuddyTemplateDto;
import com.pulseport.buddy.dto.BuddyTemplateRequest;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.SortGuard;
import com.pulseport.member.BuddyLanguage;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;

/** Platform Admin management of the Buddy template messages (spec 9.x /platform/buddy-templates). */
@Service
@RequiredArgsConstructor
public class BuddyTemplateService {

    static final Set<String> SORTABLE = Set.of("id", "category", "language", "conditionKey", "active", "createdAt", "updatedAt");
    private static final String TARGET = "BUDDY_TEMPLATE";

    private final BuddyMessageTemplateRepository repository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<BuddyTemplateDto> list(BuddyCategory category, BuddyLanguage language, Boolean active, Pageable pageable) {
        Specification<BuddyMessageTemplate> spec = (root, query, cb) -> cb.conjunction();
        if (category != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("category"), category));
        }
        if (language != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("language"), language));
        }
        if (active != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("active"), active));
        }
        Page<BuddyMessageTemplate> page = repository.findAll(spec, SortGuard.allow(pageable, SORTABLE));
        return PageResponse.from(page, page.getContent().stream().map(BuddyTemplateDto::from).toList());
    }

    @Transactional(readOnly = true)
    public BuddyTemplateDto get(Long id) {
        return BuddyTemplateDto.from(find(id));
    }

    @Transactional
    @Audited(action = "BUDDY_TEMPLATE_CREATED", targetType = TARGET, targetId = "#result.id()",
            details = "{category: #result.category().name(), language: #result.language().name()}")
    public BuddyTemplateDto create(BuddyTemplateRequest request) {
        BuddyMessageTemplate template = BuddyMessageTemplate.builder().createdAt(Instant.now(clock)).build();
        apply(template, request);
        template.setActive(request.active() == null || request.active());
        return BuddyTemplateDto.from(repository.save(template));
    }

    @Transactional
    @Audited(action = "BUDDY_TEMPLATE_UPDATED", targetType = TARGET, targetId = "#id",
            details = "{category: #result.category().name(), language: #result.language().name(), active: #result.active()}")
    public BuddyTemplateDto update(Long id, BuddyTemplateRequest request) {
        BuddyMessageTemplate template = find(id);
        apply(template, request);
        if (request.active() != null) {
            template.setActive(request.active());
        }
        template.setUpdatedAt(Instant.now(clock));
        return BuddyTemplateDto.from(repository.save(template));
    }

    @Transactional
    @Audited(action = "BUDDY_TEMPLATE_DELETED", targetType = TARGET, targetId = "#id")
    public void delete(Long id) {
        repository.delete(find(id));
    }

    private BuddyMessageTemplate find(Long id) {
        return repository.findById(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Template not found"));
    }

    private static void apply(BuddyMessageTemplate template, BuddyTemplateRequest request) {
        String text = request.messageText().trim();
        Set<String> unknown = new TreeSet<>();
        Matcher m = BuddyTemplateEngine.PLACEHOLDER.matcher(text);
        while (m.find()) {
            if (!BuddyTemplateEngine.PLACEHOLDERS.contains(m.group(1))) {
                unknown.add("{" + m.group(1) + "}");
            }
        }
        if (!unknown.isEmpty()) {
            String message = "Unknown placeholder " + String.join(", ", unknown) + ". Allowed: {buddy_name}, {streak}, {days}, {steps}";
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, message,
                    List.of(new ApiResponse.FieldErrorItem("messageText", message)));
        }
        template.setCategory(request.category());
        template.setLanguage(request.language());
        if (request.conditionKey() != null) { // omitted keeps the current value (ANY on create), like active
            template.setConditionKey(request.conditionKey());
        }
        template.setMessageText(text);
    }
}
