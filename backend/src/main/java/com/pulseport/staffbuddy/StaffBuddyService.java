package com.pulseport.staffbuddy;

import com.pulseport.audit.Audited;
import com.pulseport.buddy.AiClient;
import com.pulseport.buddy.AiProperties;
import com.pulseport.buddy.BuddyService;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.GymPlanLimits;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.BuddyLanguage;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.ActionItem;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.Brief;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.ChatRequest;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.Message;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.Reply;
import com.pulseport.staffbuddy.dto.StaffBuddyDtos.Usage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Staff Pulsy (M6.5, D38). Quick questions and the daily brief come from templates over the computed
 * figures. Free text goes to the AI after these checks: plan flag for gym staff (AI_DISABLED), the staff
 * AI consent (CONSENT_REQUIRED), the user's daily limit (AI_LIMIT_REACHED), then the staff and platform
 * caps (fixed fallback text). One reply is taken from the allowance atomically before the provider call
 * and given back if the call fails. No database transaction is open during the provider call. Identity,
 * role, gym and branch come only from the JWT.
 */
@Slf4j
@Service
public class StaffBuddyService {

    private final StaffBuddyFacts factsBuilder;
    private final StaffAiMessageRepository messageRepository;
    private final StaffAiUsageRepository usageRepository;
    private final StaffAiConsentRepository consentRepository;
    private final GymRepository gymRepository;
    private final GymPlanLimits gymPlanLimits;
    private final BuddyService buddyService;
    private final AiClient aiClient;
    private final AiProperties aiProperties;
    private final StaffBuddyProperties properties;
    private final Clock clock;
    private final TransactionTemplate tx;

    public StaffBuddyService(StaffBuddyFacts factsBuilder, StaffAiMessageRepository messageRepository,
                             StaffAiUsageRepository usageRepository, StaffAiConsentRepository consentRepository,
                             GymRepository gymRepository, GymPlanLimits gymPlanLimits, BuddyService buddyService, AiClient aiClient,
                             AiProperties aiProperties, StaffBuddyProperties properties, Clock clock,
                             PlatformTransactionManager transactionManager) {
        this.factsBuilder = factsBuilder;
        this.messageRepository = messageRepository;
        this.usageRepository = usageRepository;
        this.consentRepository = consentRepository;
        this.gymRepository = gymRepository;
        this.gymPlanLimits = gymPlanLimits;
        this.buddyService = buddyService;
        this.aiClient = aiClient;
        this.aiProperties = aiProperties;
        this.properties = properties;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** What the caller may use today. limit is 0 when the gym's plan has no Pulse Buddy. */
    record Access(Long userId, Role role, Long gymId, LocalDate today, boolean planEnabled, boolean consentGiven, int limit) {}

    Access access() {
        Long userId = TenantContext.getUserId();
        Role role = TenantContext.getRole();
        Long gymId = TenantContext.getGymId();
        boolean planEnabled = role == Role.PLATFORM_ADMIN || gymRepository.findById(gymId).flatMap(gymPlanLimits::currentPlan)
                .map(p -> Boolean.TRUE.equals(p.getAiBuddyEnabled())).orElse(false);
        return new Access(userId, role, gymId, PlatformTime.today(clock), planEnabled, consentRepository.existsById(userId),
                planEnabled ? properties.dailyLimit() : 0);
    }

    /** The dashboard brief: what needs attention today, from templates (no consent, no AI). */
    public Brief brief(Long branchId, BuddyLanguage language) {
        StaffBuddyFacts.Facts facts = tx.execute(status -> factsBuilder.build(branchId));
        StaffBuddyTemplates.Answer answer = StaffBuddyTemplates.answer(StaffBuddyIntent.TODAY, facts, language);
        return new Brief(facts.today(), facts.scopeName(), answer.text(), answer.actions());
    }

    public Reply chat(ChatRequest request) {
        BuddyLanguage language = request.language() == null ? BuddyLanguage.ENGLISH : request.language();
        return request.intent() != null ? quickQuestion(request, language) : aiChat(request, language);
    }

    private Reply quickQuestion(ChatRequest request, BuddyLanguage language) {
        StaffBuddyIntent intent = request.intent();
        return tx.execute(status -> {
            Access access = access();
            if (!intent.allowedFor(access.role())) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "This quick question is not available for your role",
                        List.of(new ApiResponse.FieldErrorItem("intent", "Not available for your role")));
            }
            StaffBuddyFacts.Facts facts = factsBuilder.build(request.branchId());
            StaffBuddyTemplates.Answer answer = StaffBuddyTemplates.answer(intent, facts, language);
            String question = request.message() == null || request.message().isBlank() ? intent.name() : request.message().strip();
            save(access, StaffAiMessage.Sender.STAFF, question);
            save(access, StaffAiMessage.Sender.BUDDY, answer.text());
            return new Reply(answer.text(), answer.actions(), null, false, remaining(access));
        });
    }

    private record Prepared(Access access, String systemPrompt, List<AiClient.Turn> history, StaffBuddyFacts.Facts facts,
                            boolean reserved) {}

    private Reply aiChat(ChatRequest request, BuddyLanguage language) {
        String message = request.message().strip();
        Prepared prepared = tx.execute(status -> prepare(message, request.branchId(), language));
        Access access = prepared.access();
        StaffBuddyReplyParser.Parsed parsed = null;
        int tokens = 0;
        if (prepared.reserved()) {
            try {
                AiClient.AiReply aiReply = aiClient.generate(new AiClient.AiRequest(prepared.systemPrompt(), prepared.history(), message, true));
                parsed = StaffBuddyReplyParser.parse(aiReply.text(), access.role(), prepared.facts());
                if (parsed == null) {
                    log.warn("Staff AI reply was not valid JSON; answering with the fallback");
                } else {
                    tokens = Math.max(0, aiReply.tokensUsed());
                }
            } catch (AiClient.AiUnavailableException e) {
                log.debug("AI unavailable: {}", e.getMessage());
            } catch (RuntimeException e) {
                // Pulsy never breaks the app: any provider error becomes the fallback
                log.warn("Staff AI call failed unexpectedly: {}", e.getClass().getSimpleName());
            }
        }
        boolean fallback = parsed == null;
        String reply = fallback ? StaffBuddyPrompts.unavailable(language) : parsed.reply();
        List<ActionItem> actions = fallback ? List.of() : parsed.actions();
        int finalTokens = tokens;
        Integer remaining = tx.execute(status -> {
            if (prepared.reserved() && fallback) {
                usageRepository.release(access.userId(), access.today());
            } else if (finalTokens > 0) {
                usageRepository.addTokens(access.userId(), access.today(), finalTokens);
            }
            save(access, StaffAiMessage.Sender.BUDDY, reply);
            return remaining(access);
        });
        return new Reply(reply, actions, fallback ? null : parsed.draft(), fallback, remaining == null ? 0 : remaining);
    }

    private Prepared prepare(String message, Long branchId, BuddyLanguage language) {
        Access access = access();
        if (!access.planEnabled()) {
            throw new BusinessException(ErrorCode.AI_DISABLED, "Pulsy's AI answers are not part of your gym's plan.");
        }
        if (!access.consentGiven()) {
            throw new BusinessException(ErrorCode.CONSENT_REQUIRED, "Agree to the Pulsy AI consent first.",
                    List.of(new ApiResponse.FieldErrorItem("consent", "AI consent is required to chat with Pulsy")));
        }
        if (usageRepository.usedOn(access.userId(), access.today()) >= access.limit()) {
            throw limitReached();
        }
        List<StaffAiMessage> recent = messageRepository.findByUserIdOrderByCreatedAtDescIdDesc(access.userId(),
                PageRequest.of(0, aiProperties.historyMessages())).getContent();
        List<AiClient.Turn> history = new ArrayList<>();
        for (int i = recent.size() - 1; i >= 0; i--) {
            history.add(new AiClient.Turn(recent.get(i).getSender() == StaffAiMessage.Sender.STAFF, recent.get(i).getContent()));
        }
        StaffBuddyFacts.Facts facts = factsBuilder.build(branchId);
        String systemPrompt = StaffBuddyPrompts.systemPrompt(access.role(), language, facts.asContext(),
                StaffBuddyAction.forRole(access.role()));
        boolean reserved = false;
        if (capsReached(access.today())) {
            log.warn("Staff or platform AI daily cap reached; answering with the fallback");
        } else {
            if (usageRepository.reserve(access.userId(), access.gymId(), access.today(), access.limit()) == 0) {
                throw limitReached();
            }
            reserved = true;
        }
        save(access, StaffAiMessage.Sender.STAFF, message);
        return new Prepared(access, systemPrompt, history, facts, reserved);
    }

    /** The staff cap and the platform cap (which counts member, recap and staff calls). */
    private boolean capsReached(LocalDate today) {
        return usageRepository.usedByAllStaffOn(today) >= properties.dailyCap()
                || buddyService.usedByAllOn(today) >= aiProperties.globalDailyCap();
    }

    private static BusinessException limitReached() {
        return new BusinessException(ErrorCode.AI_LIMIT_REACHED,
                "You have used today's Pulsy AI answers. Quick questions still work, and the AI is back tomorrow.");
    }

    private int remaining(Access access) {
        return Math.max(0, access.limit() - usageRepository.usedOn(access.userId(), access.today()));
    }

    private void save(Access access, StaffAiMessage.Sender sender, String content) {
        messageRepository.save(StaffAiMessage.builder().userId(access.userId()).gymId(access.gymId()).sender(sender)
                .content(content).createdAt(Instant.now(clock)).build());
    }

    /** The caller's own chat history, newest first. */
    public PageResponse<Message> messages(Pageable pageable) {
        return tx.execute(status -> {
            Page<StaffAiMessage> page = messageRepository.findByUserIdOrderByCreatedAtDescIdDesc(TenantContext.getUserId(),
                    PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
            return PageResponse.from(page, page.getContent().stream()
                    .map(m -> new Message(m.getId(), m.getSender().name(), m.getContent(), m.getCreatedAt())).toList());
        });
    }

    /** Who changed what, for the audit row. */
    public record Change(Long userId, Long gymId, int count) {}

    @Transactional
    @Audited(action = "STAFF_AI_HISTORY_CLEARED", targetType = "USER", targetId = "#result.userId()", gymId = "#result.gymId()",
            details = "{messages: #result.count()}")
    public Change clearMessages() {
        Long userId = TenantContext.getUserId();
        return new Change(userId, TenantContext.getGymId(), messageRepository.deleteByUser(userId));
    }

    @Transactional
    @Audited(action = "STAFF_AI_CONSENT_CHANGED", targetType = "USER", targetId = "#result.userId()", gymId = "#result.gymId()",
            details = "{consent: #consent}")
    public Change setConsent(boolean consent) {
        Long userId = TenantContext.getUserId();
        int changed = consent ? consentRepository.give(userId) : consentRepository.withdraw(userId);
        return new Change(userId, TenantContext.getGymId(), changed);
    }

    public Usage usage() {
        return tx.execute(status -> {
            Access access = access();
            int used = usageRepository.usedOn(access.userId(), access.today());
            return new Usage(access.today(), used, access.limit(), Math.max(0, access.limit() - used), access.planEnabled(),
                    access.consentGiven());
        });
    }
}
