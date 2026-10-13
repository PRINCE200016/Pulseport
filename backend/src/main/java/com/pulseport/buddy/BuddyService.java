package com.pulseport.buddy;

import com.pulseport.auth.User;
import com.pulseport.buddy.dto.BuddyChatRequest;
import com.pulseport.buddy.dto.BuddyChatResponse;
import com.pulseport.buddy.dto.BuddyMessageDto;
import com.pulseport.buddy.dto.BuddyUsageDto;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.gym.GymPlanLimits;
import com.pulseport.gym.GymRepository;
import com.pulseport.health.WorkoutType;
import com.pulseport.health.WorkoutTypeRepository;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.MemberProfile;
import com.pulseport.platform.SubscriptionPlan;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Pulse Buddy chat (spec 10.3, D35). Order of checks: plan flag (AI_DISABLED), AI consent
 * (CONSENT_REQUIRED), the member's daily limit (AI_LIMIT_REACHED), then the platform daily cap
 * (template fallback). One message of the allowance is taken atomically before the provider call and
 * given back if the call fails, so usage counts successful AI replies only. No database transaction is
 * open during the provider call. Identity and gym come only from the JWT (D4).
 */
@Slf4j
@Service
public class BuddyService {

    private final CurrentMember currentMember;
    private final GymRepository gymRepository;
    private final GymPlanLimits gymPlanLimits;
    private final AiMessageRepository messageRepository;
    private final AiUsageDailyRepository usageRepository;
    private final WorkoutTypeRepository workoutTypeRepository;
    private final BuddyContextBuilder contextBuilder;
    private final AiClient aiClient;
    private final AiProperties properties;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final BuddyTemplateEngine templates;

    public BuddyService(CurrentMember currentMember, GymRepository gymRepository, GymPlanLimits gymPlanLimits,
                        AiMessageRepository messageRepository, AiUsageDailyRepository usageRepository,
                        WorkoutTypeRepository workoutTypeRepository, BuddyContextBuilder contextBuilder, AiClient aiClient,
                        AiProperties properties, Clock clock, PlatformTransactionManager transactionManager,
                        BuddyTemplateEngine templates) {
        this.currentMember = currentMember;
        this.gymRepository = gymRepository;
        this.gymPlanLimits = gymPlanLimits;
        this.messageRepository = messageRepository;
        this.usageRepository = usageRepository;
        this.workoutTypeRepository = workoutTypeRepository;
        this.contextBuilder = contextBuilder;
        this.aiClient = aiClient;
        this.properties = properties;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.templates = templates;
    }

    /** What the caller may use today. limit is 0 when the gym's plan has no Pulse Buddy. */
    record Access(User member, MemberProfile profile, LocalDate today, boolean planEnabled, boolean consentGiven, int limit) {}

    Access access() {
        User member = currentMember.user();
        MemberProfile profile = currentMember.profileOrDefault(member);
        Optional<SubscriptionPlan> plan = gymRepository.findById(member.getGymId()).flatMap(gymPlanLimits::currentPlan);
        boolean planEnabled = plan.map(p -> Boolean.TRUE.equals(p.getAiBuddyEnabled())).orElse(false);
        int limit = planEnabled ? Math.max(0, Math.min(plan.get().getAiDailyLimitPerMember(), properties.memberDailyLimit())) : 0;
        return new Access(member, profile, currentMember.today(member), planEnabled,
                Boolean.TRUE.equals(profile.getAiBuddyEnabled()), limit);
    }

    static void requireEnabled(Access access) {
        if (!access.planEnabled()) {
            throw new BusinessException(ErrorCode.AI_DISABLED, "Pulse Buddy is not part of your gym's plan.");
        }
        if (!access.consentGiven()) {
            throw new BusinessException(ErrorCode.CONSENT_REQUIRED, "Turn on the Pulse Buddy consent in Settings to chat.",
                    List.of(new ApiResponse.FieldErrorItem("aiConsent", "AI consent is required to chat with Pulse Buddy")));
        }
    }

    /** Successful AI calls on {@code day} across the platform, chat and recaps (D35 free-quota cap). */
    public long usedByAllOn(LocalDate day) {
        return usageRepository.usedByAllOn(day, day.atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    boolean globalCapReached(LocalDate today) {
        return usedByAllOn(today) >= properties.globalDailyCap();
    }

    private record Prepared(Access access, String systemPrompt, List<AiClient.Turn> history, Map<Long, String> workoutTypes,
                            boolean reserved) {}

    public BuddyChatResponse chat(BuddyChatRequest request) {
        String message = request.message().strip();
        Prepared prepared = tx.execute(status -> prepare(message));
        Access access = prepared.access();
        BuddyChatResponse.BuddyLogProposal proposal = null;
        String type = BuddyChatResponse.TEXT;
        String reply = null;
        int tokens = 0;
        if (prepared.reserved()) {
            try {
                AiClient.AiReply aiReply = aiClient.generate(new AiClient.AiRequest(prepared.systemPrompt(), prepared.history(), message, true));
                BuddyReplyParser.Parsed parsed = BuddyReplyParser.parse(aiReply.text(), access.today(), prepared.workoutTypes());
                if (parsed == null) {
                    log.warn("AI reply was not valid JSON; answering with the fallback");
                } else {
                    type = parsed.type();
                    proposal = parsed.proposal();
                    reply = parsed.proposalRejected() ? BuddyPrompts.proposalRejected(access.profile().getBuddyLanguage()) : parsed.reply();
                    tokens = Math.max(0, aiReply.tokensUsed());
                }
            } catch (AiClient.AiUnavailableException e) {
                log.debug("AI unavailable: {}", e.getMessage());
            } catch (RuntimeException e) {
                // The app never breaks because of the AI (spec 10.5): any provider error becomes the fallback
                log.warn("AI call failed unexpectedly: {}", e.getClass().getSimpleName());
            }
        }
        boolean fallback = reply == null;
        String finalReply = fallback ? BuddyPrompts.unavailable(access.profile().getBuddyLanguage()) : reply;
        int finalTokens = tokens;
        Integer remaining = tx.execute(status -> {
            if (prepared.reserved() && fallback) {
                usageRepository.release(access.member().getId(), access.today());
            } else if (finalTokens > 0) {
                usageRepository.addTokens(access.member().getId(), access.today(), finalTokens);
            }
            save(access, AiMessage.Sender.BUDDY, finalReply);
            return Math.max(0, access.limit() - usageRepository.usedOn(access.member().getId(), access.today()));
        });
        return new BuddyChatResponse(type, finalReply, proposal, fallback, remaining == null ? 0 : remaining);
    }

    private Prepared prepare(String message) {
        Access access = access();
        requireEnabled(access);
        Long memberId = access.member().getId();
        if (usageRepository.usedOn(memberId, access.today()) >= access.limit()) {
            throw limitReached(access);
        }
        List<AiMessage> recent = messageRepository.findByMemberIdOrderByCreatedAtDescIdDesc(memberId,
                PageRequest.of(0, properties.historyMessages())).getContent();
        List<AiClient.Turn> history = new ArrayList<>();
        for (int i = recent.size() - 1; i >= 0; i--) {
            history.add(new AiClient.Turn(recent.get(i).getSender() == AiMessage.Sender.MEMBER, recent.get(i).getContent()));
        }
        Map<Long, String> workoutTypes = new LinkedHashMap<>();
        for (WorkoutType type : workoutTypeRepository.findByActiveTrueOrderByNameAsc()) {
            workoutTypes.put(type.getId(), type.getName());
        }
        String systemPrompt = BuddyPrompts.chatSystemPrompt(BuddyPrompts.buddyName(access.profile().getBuddyName()),
                access.profile().getBuddyLanguage(), contextBuilder.build(access.member(), access.profile(), access.today()), workoutTypes);
        boolean reserved = false;
        if (!globalCapReached(access.today())) {
            if (usageRepository.reserve(access.member().getGymId(), memberId, access.today(), access.limit()) == 0) {
                throw limitReached(access);
            }
            reserved = true;
        } else {
            log.warn("Platform AI daily cap of {} reached; answering with the fallback", properties.globalDailyCap());
        }
        save(access, AiMessage.Sender.MEMBER, message);
        return new Prepared(access, systemPrompt, history, workoutTypes, reserved);
    }

    private BusinessException limitReached(Access access) {
        return new BusinessException(ErrorCode.AI_LIMIT_REACHED, templates.pick(BuddyCategory.LIMIT_REACHED,
                access.profile().getBuddyLanguage(),
                Map.of("buddy_name", BuddyPrompts.buddyName(access.profile().getBuddyName()))));
    }

    private void save(Access access, AiMessage.Sender sender, String content) {
        messageRepository.save(AiMessage.builder().gymId(access.member().getGymId()).branchId(access.member().getBranchId())
                .memberId(access.member().getId()).sender(sender).content(content).createdAt(Instant.now(clock)).build());
    }

    /** The member's own chat history, newest first. */
    public PageResponse<BuddyMessageDto> messages(Pageable pageable) {
        return tx.execute(status -> {
            Long memberId = currentMember.user().getId();
            Page<AiMessage> page = messageRepository.findByMemberIdOrderByCreatedAtDescIdDesc(memberId,
                    PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
            return PageResponse.from(page, page.getContent().stream().map(BuddyMessageDto::from).toList());
        });
    }

    /** Deletes the member's whole chat history; returns how many messages were removed. */
    public int clearMessages() {
        Integer deleted = tx.execute(status -> messageRepository.deleteByMember(currentMember.user().getId()));
        return deleted == null ? 0 : deleted;
    }

    public BuddyUsageDto usage() {
        return tx.execute(status -> {
            Access access = access();
            int used = usageRepository.usedOn(access.member().getId(), access.today());
            return new BuddyUsageDto(access.today(), used, access.limit(), Math.max(0, access.limit() - used),
                    access.planEnabled(), access.consentGiven());
        });
    }
}
