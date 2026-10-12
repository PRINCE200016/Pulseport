package com.pulseport.buddy;

import com.pulseport.buddy.dto.WeeklyRecapDto;
import com.pulseport.health.MemberAchievementService;
import com.pulseport.health.dto.WeeklySummaryDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Lazy weekly recap of last week (spec 10.2, 10.5): written by the AI on the member's first request of
 * the week and cached in ai_weekly_recaps. Without the plan flag, the AI consent, provider access or
 * platform quota, a numbers-only template is returned and nothing is cached, so the AI can still write
 * the recap later in the week. Does not use the member's chat allowance.
 */
@Slf4j
@Service
public class WeeklyRecapService {

    static final int MAX_RECAP_CHARS = 1500;

    private final BuddyService buddyService;
    private final MemberAchievementService achievementService;
    private final AiWeeklyRecapRepository recapRepository;
    private final AiClient aiClient;
    private final Clock clock;
    private final TransactionTemplate tx;

    public WeeklyRecapService(BuddyService buddyService, MemberAchievementService achievementService,
                              AiWeeklyRecapRepository recapRepository, AiClient aiClient, Clock clock,
                              PlatformTransactionManager transactionManager) {
        this.buddyService = buddyService;
        this.achievementService = achievementService;
        this.recapRepository = recapRepository;
        this.aiClient = aiClient;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    public WeeklyRecapDto recap() {
        BuddyService.Access access = tx.execute(status -> buddyService.access());
        WeeklySummaryDto summary = achievementService.weeklySummary("last");
        Long memberId = access.member().getId();
        AiWeeklyRecap cached = tx.execute(status -> recapRepository.findByMemberIdAndWeekStart(memberId, summary.from()).orElse(null));
        if (cached != null) {
            return dto(summary, cached);
        }
        boolean aiAllowed = access.planEnabled() && access.consentGiven()
                && Boolean.FALSE.equals(tx.execute(status -> buddyService.globalCapReached(access.today())));
        String text = aiAllowed ? generate(access, summary) : null;
        if (text != null && !text.isBlank()) {
            String content = text.strip().length() > MAX_RECAP_CHARS ? text.strip().substring(0, MAX_RECAP_CHARS) : text.strip();
            AiWeeklyRecap stored = tx.execute(status -> {
                recapRepository.insertIfAbsent(access.member().getGymId(), memberId, summary.from(), content, Instant.now(clock));
                return recapRepository.findByMemberIdAndWeekStart(memberId, summary.from()).orElseThrow();
            });
            return dto(summary, stored);
        }
        return new WeeklyRecapDto(summary.from(), summary.to(), BuddyPrompts.recapTemplate(access.profile().getBuddyLanguage(), summary),
                false, Instant.now(clock));
    }

    /** The AI's recap text, or null when the provider is unavailable (no transaction is open here). */
    private String generate(BuddyService.Access access, WeeklySummaryDto summary) {
        try {
            AiClient.AiReply reply = aiClient.generate(new AiClient.AiRequest(
                    BuddyPrompts.recapSystemPrompt(BuddyPrompts.buddyName(access.profile().getBuddyName()), access.profile().getBuddyLanguage()),
                    List.of(), BuddyPrompts.recapNumbers(summary), false));
            return reply == null ? null : reply.text();
        } catch (AiClient.AiUnavailableException e) {
            log.debug("AI unavailable for the weekly recap: {}", e.getMessage());
        } catch (RuntimeException e) {
            log.warn("AI recap failed unexpectedly: {}", e.getClass().getSimpleName());
        }
        return null;
    }

    private static WeeklyRecapDto dto(WeeklySummaryDto summary, AiWeeklyRecap recap) {
        return new WeeklyRecapDto(recap.getWeekStart(), summary.to(), recap.getContent(), true, recap.getCreatedAt());
    }
}
