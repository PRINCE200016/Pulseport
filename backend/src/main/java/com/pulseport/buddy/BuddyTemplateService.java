package com.pulseport.buddy;

import com.pulseport.audit.Audited;
import com.pulseport.auth.User;
import com.pulseport.buddy.dto.BuddyTemplateDto;
import com.pulseport.buddy.dto.BuddyTemplateRequest;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.health.DailyHealthLog;
import com.pulseport.health.DailyHealthLogRepository;
import com.pulseport.health.StreakEngine;
import com.pulseport.health.WorkoutLogRepository;
import com.pulseport.member.BuddyLanguage;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.MemberProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Buddy template messages (M5.2): the Platform Admin's template list, the Home message of the day
 * and the reaction after a log save. No AI call is ever made here.
 */
@Service
@RequiredArgsConstructor
public class BuddyTemplateService {

    /** Last resort when an admin deactivated every template of a category the app depends on. */
    private static final Map<BuddyTemplateCategory, String> BUILT_IN = Map.of(
            BuddyTemplateCategory.LIMIT_REACHED, "I'm done for today. Use quick log, see you tomorrow!",
            BuddyTemplateCategory.AI_UNAVAILABLE, "Can't think right now. Want to use quick log instead?",
            BuddyTemplateCategory.WEEKLY_RECAP, "Here is your week. Let's keep going!");

    private final BuddyMessageTemplateRepository templateRepository;
    private final CurrentMember currentMember;
    private final DailyHealthLogRepository dailyRepository;
    private final WorkoutLogRepository workoutRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<BuddyTemplateDto> all(BuddyTemplateCategory category, BuddyLanguage language) {
        return templateRepository.findAllByOrderByCategoryAscLanguageAscIdAsc().stream()
                .filter(t -> category == null || t.getCategory() == category)
                .filter(t -> language == null || t.getLanguage() == language)
                .map(BuddyTemplateDto::from).toList();
    }

    @Transactional
    @Audited(action = "BUDDY_TEMPLATE_CREATED", targetType = "BUDDY_TEMPLATE", targetId = "#result.id()",
            details = "{category: #result.category().name(), language: #result.language().name(), conditionKey: #result.conditionKey()}")
    public BuddyTemplateDto create(BuddyTemplateRequest request) {
        BuddyMessageTemplate template = BuddyMessageTemplate.builder().createdAt(Instant.now(clock)).build();
        apply(template, request);
        if (request.active() == null) {
            template.setActive(true);
        }
        return BuddyTemplateDto.from(templateRepository.save(template));
    }

    @Transactional
    @Audited(action = "BUDDY_TEMPLATE_UPDATED", targetType = "BUDDY_TEMPLATE", targetId = "#id",
            details = "{category: #result.category().name(), language: #result.language().name(), active: #result.active()}")
    public BuddyTemplateDto update(Long id, BuddyTemplateRequest request) {
        BuddyMessageTemplate template = find(id);
        apply(template, request);
        template.setUpdatedAt(Instant.now(clock));
        return BuddyTemplateDto.from(templateRepository.save(template));
    }

    @Transactional
    @Audited(action = "BUDDY_TEMPLATE_DELETED", targetType = "BUDDY_TEMPLATE", targetId = "#id")
    public void delete(Long id) {
        templateRepository.delete(find(id));
    }

    /** Today's Home message (D36 greeting): comeback, goal hit, streak or morning, in the buddy language. */
    @Transactional(readOnly = true)
    public String homeMessage(User member, MemberProfile profile, LocalDate today) {
        BuddyTemplates.Facts facts = facts(member, profile, today, today);
        BuddyTemplates.Choice choice = BuddyTemplates.forHome(facts);
        // Stable for the member and the day, so the message does not change on every refresh
        long seed = Objects.hash(member.getId(), today);
        return pick(choice, member, profile, seed);
    }

    /**
     * The reaction after the caller saved a log (spec 4.4 step 5).
     *
     * @param workoutMinutes minutes of the workout just added, or null for a daily log save
     */
    @Transactional(readOnly = true)
    public String logReaction(LocalDate date, Integer workoutMinutes) {
        User member = currentMember.user();
        MemberProfile profile = currentMember.profileOrDefault(member);
        LocalDate today = currentMember.today(member);
        BuddyTemplates.Choice choice = BuddyTemplates.forLogReaction(facts(member, profile, today, date), date.equals(today),
                workoutMinutes);
        return pick(choice, member, profile, ThreadLocalRandom.current().nextLong());
    }

    /** A message of a category with only fixed values (limit reached, AI unavailable, weekly recap). */
    @Transactional(readOnly = true)
    public String message(BuddyTemplateCategory category, List<String> conditions, Map<String, String> values,
                          User member, MemberProfile profile) {
        String text = pick(new BuddyTemplates.Choice(category, conditions, values), member, profile,
                ThreadLocalRandom.current().nextLong());
        return text != null ? text : BUILT_IN.getOrDefault(category, BUILT_IN.get(BuddyTemplateCategory.AI_UNAVAILABLE));
    }

    private String pick(BuddyTemplates.Choice choice, User member, MemberProfile profile, long seed) {
        Map<String, String> common = new HashMap<>();
        common.put("buddy", profile.getBuddyName());
        String first = member.getFullName() == null ? "" : member.getFullName().trim().split("\\s+")[0];
        if (!first.isEmpty()) {
            common.put("name", first);
        }
        return BuddyTemplates.pick(templateRepository.findByCategoryAndActiveTrueOrderByIdAsc(choice.category()), choice,
                profile.getBuddyLanguage(), common, seed).orElse(null);
    }

    private BuddyTemplates.Facts facts(User member, MemberProfile profile, LocalDate today, LocalDate day) {
        DailyHealthLog dayLog = dailyRepository.findByMemberIdAndLogDate(member.getId(), day).orElse(null);
        boolean dayLogged = dayLog != null || !workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), day).isEmpty();
        LocalDate yesterday = today.minusDays(1);
        DailyHealthLog yLog = dailyRepository.findByMemberIdAndLogDate(member.getId(), yesterday).orElse(null);
        boolean yLogged = yLog != null || !workoutRepository.findByMemberIdAndLogDateOrderByIdAsc(member.getId(), yesterday).isEmpty();
        LocalDate lastLogged = dailyRepository.findLastLogDate(member.getId());
        return new BuddyTemplates.Facts(today, dayLogged, dayLog == null ? null : dayLog.getSteps(),
                dayLog == null ? null : dayLog.getSleepMinutes(),
                dayLog == null || dayLog.getWaterGlasses() == null ? null : dayLog.getWaterGlasses().intValue(),
                profile.getStepGoal(), profile.getSleepGoalMinutes(), profile.getWaterGoal(),
                StreakEngine.currentAsOf(profile.getCurrentStreak(), lastLogged, today), lastLogged, yLogged,
                yLog == null ? null : yLog.getSteps(), yLog == null ? null : yLog.getSleepMinutes());
    }

    private BuddyMessageTemplate find(Long id) {
        return templateRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Buddy template not found"));
    }

    private static void apply(BuddyMessageTemplate template, BuddyTemplateRequest request) {
        String condition = request.conditionKey() == null || request.conditionKey().isBlank()
                ? BuddyTemplateCategory.ANY : request.conditionKey().trim().toUpperCase();
        if (!request.category().allowedConditions().contains(condition)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "This condition does not exist for the category",
                    List.of(new ApiResponse.FieldErrorItem("conditionKey",
                            "Use one of " + String.join(", ", request.category().allowedConditions()))));
        }
        String text = request.messageText().trim();
        Set<String> unknown = new java.util.TreeSet<>(BuddyTemplates.placeholders(text));
        unknown.removeAll(BuddyTemplates.PLACEHOLDERS);
        if (!unknown.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "The message uses unknown placeholders",
                    List.of(new ApiResponse.FieldErrorItem("messageText", "Unknown placeholders: {" + String.join("}, {", unknown)
                            + "}. Allowed: {" + String.join("}, {", new java.util.TreeSet<>(BuddyTemplates.PLACEHOLDERS)) + "}")));
        }
        template.setCategory(request.category());
        template.setLanguage(request.language());
        template.setConditionKey(condition);
        template.setMessageText(text);
        if (request.active() != null) {
            template.setActive(request.active());
        }
    }
}
