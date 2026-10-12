package com.pulseport.buddy;

import com.pulseport.auth.User;
import com.pulseport.buddy.ai.AiClient;
import com.pulseport.buddy.ai.AiClient.AiUnavailableException;
import com.pulseport.buddy.ai.AiProperties;
import com.pulseport.buddy.dto.BuddyChatResponse;
import com.pulseport.buddy.dto.BuddyMessageDto;
import com.pulseport.buddy.dto.BuddyMessagesDto;
import com.pulseport.buddy.dto.BuddyUsageDto;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.gym.GymPlanLimits;
import com.pulseport.gym.GymRepository;
import com.pulseport.health.WorkoutTypeRepository;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.MemberProfile;
import com.pulseport.platform.SubscriptionPlan;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pulse Buddy chat (M5.3, spec 9.9 and 10.3, D35). Order of checks: plan (AI_DISABLED), AI consent
 * (CONSENT_REQUIRED), the member's daily limit and the platform's daily cap (AI_LIMIT_REACHED with
 * the limit template as message). The AI call runs outside any database transaction so no
 * connection is held while waiting for the provider. Only successful replies are counted; on any
 * provider failure the member gets the AI_UNAVAILABLE template (type FALLBACK), never a 500.
 * Message content is never logged.
 */
@Slf4j
@Service
public class BuddyChatService {

    static final int PAGE_DEFAULT = 30;
    static final int PAGE_MAX = 100;

    private final CurrentMember currentMember;
    private final GymRepository gymRepository;
    private final GymPlanLimits gymPlanLimits;
    private final AiMessageRepository messageRepository;
    private final AiUsageRepository usageRepository;
    private final WorkoutTypeRepository workoutTypeRepository;
    private final BuddyContextBuilder contextBuilder;
    private final BuddyTemplateService templateService;
    private final AiClient aiClient;
    private final AiProperties properties;
    private final Clock clock;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public BuddyChatService(CurrentMember currentMember, GymRepository gymRepository, GymPlanLimits gymPlanLimits,
                            AiMessageRepository messageRepository, AiUsageRepository usageRepository,
                            WorkoutTypeRepository workoutTypeRepository, BuddyContextBuilder contextBuilder,
                            BuddyTemplateService templateService, AiClient aiClient, AiProperties properties, Clock clock,
                            PlatformTransactionManager transactionManager) {
        this.currentMember = currentMember;
        this.gymRepository = gymRepository;
        this.gymPlanLimits = gymPlanLimits;
        this.messageRepository = messageRepository;
        this.usageRepository = usageRepository;
        this.workoutTypeRepository = workoutTypeRepository;
        this.contextBuilder = contextBuilder;
        this.templateService = templateService;
        this.aiClient = aiClient;
        this.properties = properties;
        this.clock = clock;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactionManager);
    }

    /** Who is asking and what they may do today; identity and gym come only from the token. */
    record Caller(User member, MemberProfile profile, LocalDate today, SubscriptionPlan plan, int used, int limit) {

        boolean aiEnabled() {
            return plan != null && Boolean.TRUE.equals(plan.getAiBuddyEnabled()) && limit > 0;
        }

        boolean consent() {
            return Boolean.TRUE.equals(profile.getAiBuddyEnabled());
        }
    }

    private record Prepared(Caller caller, AiClient.AiRequest request, Map<String, BuddyPrompt.WorkoutRef> workoutTypes) {}

    public BuddyChatResponse chat(String message) {
        String text = message.trim();
        if (text.length() > properties.maxMessageChars()) {
            String error = "Message must be at most %d characters".formatted(properties.maxMessageChars());
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, error, List.of(new ApiResponse.FieldErrorItem("message", error)));
        }
        Prepared prepared = readTx.execute(tx -> prepare(text));
        Caller c = prepared.caller();

        String type;
        String reply;
        com.pulseport.buddy.dto.BuddyProposalDto proposal = null;
        int tokens = 0;
        try {
            AiClient.AiReply answer = aiClient.generate(prepared.request());
            BuddyPrompt.Parsed parsed = BuddyPrompt.parse(answer.text(), prepared.workoutTypes(), c.today());
            type = parsed.type();
            reply = parsed.reply();
            proposal = parsed.proposal();
            tokens = answer.tokensUsed();
        } catch (AiUnavailableException e) {
            log.warn("Pulse Buddy fell back to a template: {}", e.getMessage());
            type = "FALLBACK";
            reply = readTx.execute(tx -> templateService.message(BuddyTemplateCategory.AI_UNAVAILABLE, List.of(), Map.of(),
                    c.member(), c.profile()));
        }

        boolean counted = !"FALLBACK".equals(type);
        int usedTokens = tokens;
        String finalReply = reply;
        writeTx.executeWithoutResult(tx -> {
            Instant now = Instant.now(clock);
            save(c.member(), AiMessage.Sender.MEMBER, text, now);
            save(c.member(), AiMessage.Sender.BUDDY, finalReply, now.plusMillis(1));
            if (counted) {
                usageRepository.add(c.member().getGymId(), c.member().getId(), c.today(), 1, 0, usedTokens);
            }
        });
        int used = c.used() + (counted ? 1 : 0);
        return new BuddyChatResponse(type, reply, proposal, usageDto(c, used));
    }

    private Prepared prepare(String text) {
        Caller c = caller();
        if (!c.aiEnabled()) {
            throw new BusinessException(ErrorCode.AI_DISABLED, "Pulse Buddy isn't included in your gym's plan.");
        }
        if (!c.consent()) {
            throw new BusinessException(ErrorCode.CONSENT_REQUIRED, "Turn on Pulse Buddy in Settings to chat.",
                    List.of(new ApiResponse.FieldErrorItem("aiConsent", "AI consent is required to chat with Pulse Buddy")));
        }
        if (c.used() >= c.limit() || usageRepository.platformCallsOn(c.today()) >= properties.globalDailyCap()) {
            throw new BusinessException(ErrorCode.AI_LIMIT_REACHED,
                    templateService.message(BuddyTemplateCategory.LIMIT_REACHED, List.of(), Map.of(), c.member(), c.profile()));
        }
        // shortcut: parallel requests of one member may pass the limit check together and exceed it by a
        // message or two; upgrade to a reserved counter if members start scripting the endpoint.
        Map<String, BuddyPrompt.WorkoutRef> types = new LinkedHashMap<>();
        workoutTypeRepository.findByActiveTrueOrderByNameAsc()
                .forEach(t -> types.put(t.getName().toLowerCase(), new BuddyPrompt.WorkoutRef(t.getId(), t.getName())));

        String instruction = BuddyPrompt.chatInstruction(c.profile().getBuddyName(), c.profile().getBuddyLanguage(),
                types.values().stream().map(BuddyPrompt.WorkoutRef::name).toList(),
                contextBuilder.build(c.member(), c.profile(), c.today()));
        List<AiMessage> history = new ArrayList<>(messageRepository.page(c.member().getId(), null,
                PageRequest.of(0, properties.historyMessages())));
        history.sort(Comparator.comparing(AiMessage::getId));
        List<AiClient.Turn> turns = new ArrayList<>();
        for (AiMessage m : history) {
            turns.add(new AiClient.Turn(m.getSender() == AiMessage.Sender.MEMBER ? AiClient.Role.USER : AiClient.Role.MODEL,
                    m.getContent()));
        }
        turns.add(new AiClient.Turn(AiClient.Role.USER, text));
        return new Prepared(c, new AiClient.AiRequest(instruction, turns, properties.maxOutputTokens(), true), types);
    }

    public BuddyMessagesDto messages(Long before, Integer size) {
        int pageSize = size == null ? PAGE_DEFAULT : Math.max(1, Math.min(size, PAGE_MAX));
        return readTx.execute(tx -> {
            User member = currentMember.user();
            List<AiMessage> page = new ArrayList<>(messageRepository.page(member.getId(), before, PageRequest.of(0, pageSize + 1)));
            boolean more = page.size() > pageSize;
            if (more) {
                page = page.subList(0, pageSize);
            }
            List<BuddyMessageDto> items = page.stream().sorted(Comparator.comparing(AiMessage::getId)).map(BuddyMessageDto::from).toList();
            return new BuddyMessagesDto(items, more && !items.isEmpty() ? items.get(0).id() : null);
        });
    }

    public BuddyUsageDto usage() {
        return readTx.execute(tx -> {
            Caller c = caller();
            return usageDto(c, c.used());
        });
    }

    public int clear() {
        return writeTx.execute(tx -> messageRepository.deleteByMember(currentMember.user().getId()));
    }

    Caller caller() {
        User member = currentMember.user();
        MemberProfile profile = currentMember.profileOrDefault(member);
        LocalDate today = currentMember.today(member);
        SubscriptionPlan plan = gymRepository.findById(member.getGymId()).flatMap(gymPlanLimits::currentPlan).orElse(null);
        int limit = plan == null ? 0 : Math.min(plan.getAiDailyLimitPerMember(), properties.memberDailyLimit());
        return new Caller(member, profile, today, plan, usageRepository.requestsOf(member.getId(), today), limit);
    }

    private BuddyUsageDto usageDto(Caller c, int used) {
        int limit = c.aiEnabled() ? c.limit() : 0;
        return new BuddyUsageDto(c.aiEnabled(), c.consent(), used, limit, Math.max(0, limit - used), properties.maxMessageChars(),
                c.profile().getBuddyName(), c.profile().getBuddyLanguage());
    }

    private void save(User member, AiMessage.Sender sender, String content, Instant at) {
        messageRepository.save(AiMessage.builder().gymId(member.getGymId()).branchId(member.getBranchId()).memberId(member.getId())
                .sender(sender).content(content).createdAt(at).build());
    }
}
