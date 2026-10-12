package com.pulseport.buddy;

import com.pulseport.buddy.ai.AiClient;
import com.pulseport.buddy.ai.AiClient.AiUnavailableException;
import com.pulseport.buddy.ai.AiProperties;
import com.pulseport.buddy.dto.WeeklyRecapDto;
import com.pulseport.health.MemberAchievementService;
import com.pulseport.health.dto.WeeklySummaryDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;

/**
 * GET /me/weekly-recap (spec 10.2): last week's recap, written by the AI on the first open of the
 * week and cached per member and week (ai_weekly_recaps), so at most one AI call per member and
 * week. Without plan, consent, logs, quota or provider it is the numbers-only WEEKLY_RECAP template
 * (not cached). AI recaps count towards the global daily cap, not the member's message limit.
 */
@Slf4j
@Service
public class WeeklyRecapService {

    private final MemberAchievementService achievementService;
    private final BuddyChatService chatService;
    private final BuddyContextBuilder contextBuilder;
    private final BuddyTemplateService templateService;
    private final AiUsageRepository usageRepository;
    private final AiClient aiClient;
    private final AiProperties properties;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public WeeklyRecapService(MemberAchievementService achievementService, BuddyChatService chatService,
                              BuddyContextBuilder contextBuilder, BuddyTemplateService templateService,
                              AiUsageRepository usageRepository, AiClient aiClient, AiProperties properties,
                              PlatformTransactionManager transactionManager) {
        this.achievementService = achievementService;
        this.chatService = chatService;
        this.contextBuilder = contextBuilder;
        this.templateService = templateService;
        this.usageRepository = usageRepository;
        this.aiClient = aiClient;
        this.properties = properties;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactionManager);
    }

    private record Prepared(BuddyChatService.Caller caller, WeeklySummaryDto summary, String cached, AiClient.AiRequest request) {}

    public WeeklyRecapDto lastWeek() {
        Prepared p = readTx.execute(tx -> prepare());
        WeeklySummaryDto s = p.summary();
        if (p.cached() != null) {
            return new WeeklyRecapDto(s.from(), s.to(), p.cached(), "AI", s);
        }
        if (p.request() != null) {
            try {
                AiClient.AiReply answer = aiClient.generate(p.request());
                String text = BuddyPrompt.cleanText(BuddyPrompt.stripFences(answer.text()));
                if (!text.isEmpty()) {
                    BuddyChatService.Caller c = p.caller();
                    writeTx.executeWithoutResult(tx -> {
                        if (usageRepository.saveRecap(c.member().getGymId(), c.member().getId(), s.from(), text) == 1) {
                            usageRepository.add(c.member().getGymId(), c.member().getId(), c.today(), 0, 1, answer.tokensUsed());
                        }
                    });
                    return new WeeklyRecapDto(s.from(), s.to(), text, "AI", s);
                }
            } catch (AiUnavailableException e) {
                log.warn("Weekly recap fell back to a template: {}", e.getMessage());
            }
        }
        String text = readTx.execute(tx -> templateService.message(BuddyTemplateCategory.WEEKLY_RECAP,
                s.loggedDays() == 0 ? List.of("NO_LOGS") : List.of(),
                Map.of("days", String.valueOf(s.loggedDays()), "steps", BuddyTemplates.steps((int) Math.min(s.totalSteps(), Integer.MAX_VALUE)),
                        "workouts", String.valueOf(s.workouts()), "streak", String.valueOf(s.currentStreak())),
                p.caller().member(), p.caller().profile()));
        return new WeeklyRecapDto(s.from(), s.to(), text, "TEMPLATE", s);
    }

    private Prepared prepare() {
        BuddyChatService.Caller c = chatService.caller();
        WeeklySummaryDto summary = achievementService.weeklySummary("last");
        String cached = usageRepository.recapOf(c.member().getId(), summary.from());
        boolean useAi = cached == null && c.aiEnabled() && c.consent() && summary.loggedDays() > 0
                && usageRepository.platformCallsOn(c.today()) < properties.globalDailyCap();
        AiClient.AiRequest request = !useAi ? null : new AiClient.AiRequest(
                BuddyPrompt.recapInstruction(c.profile().getBuddyName(), c.profile().getBuddyLanguage(),
                        contextBuilder.build(c.member(), c.profile(), c.today()), BuddyContextBuilder.week(summary)),
                List.of(new AiClient.Turn(AiClient.Role.USER, "Write my weekly recap.")), properties.maxOutputTokens(), false);
        return new Prepared(c, summary, cached, request);
    }
}
