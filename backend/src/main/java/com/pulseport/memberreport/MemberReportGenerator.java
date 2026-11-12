package com.pulseport.memberreport;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.buddy.AiClient;
import com.pulseport.buddy.AiProperties;
import com.pulseport.buddy.AiUsageDailyRepository;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymPlanLimits;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.MemberProfile;
import com.pulseport.notification.EmailService;
import com.pulseport.notification.NotificationService;
import com.pulseport.notification.NotificationType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * Makes one member's report for one period (D97) and sends pending report emails. Called by the daily
 * job under the gym's tenant context. The report row is written with the rules text before the AI is
 * asked, so the AI is asked at most once per member and period and a report always exists; a valid AI
 * answer then replaces the text. Each step runs in its own transaction; the AI call runs outside one.
 */
@Component
@Slf4j
class MemberReportGenerator {

    /** Outcome of {@link #make}. */
    enum Outcome { AI, RULES, DEFERRED, EXISTS }

    /** AI calls left for this job run, also bounded by the platform AI daily cap. */
    static final class AiBudget {
        private int left;

        AiBudget(int left) {
            this.left = left;
        }

        boolean available(MemberReportGenerator generator) {
            return left > 0 && generator.platformAiLeft();
        }

        void take() {
            left--;
        }
    }

    private final MemberReportRepository repository;
    private final MemberReportService reports;
    private final ReportStatsBuilder statsBuilder;
    private final CurrentMember currentMember;
    private final UserRepository userRepository;
    private final GymPlanLimits gymPlanLimits;
    private final AiClient aiClient;
    private final AiProperties aiProperties;
    private final AiUsageDailyRepository aiUsageRepository;
    private final MemberReportProperties properties;
    private final NotificationService notificationService;
    private final EmailService emailService;
    private final Clock clock;
    private final TransactionTemplate tx;

    MemberReportGenerator(MemberReportRepository repository, MemberReportService reports, ReportStatsBuilder statsBuilder,
                          CurrentMember currentMember, UserRepository userRepository, GymPlanLimits gymPlanLimits, AiClient aiClient,
                          AiProperties aiProperties, AiUsageDailyRepository aiUsageRepository, MemberReportProperties properties,
                          NotificationService notificationService, EmailService emailService, Clock clock,
                          PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.reports = reports;
        this.statsBuilder = statsBuilder;
        this.currentMember = currentMember;
        this.userRepository = userRepository;
        this.gymPlanLimits = gymPlanLimits;
        this.aiClient = aiClient;
        this.aiProperties = aiProperties;
        this.aiUsageRepository = aiUsageRepository;
        this.properties = properties;
        this.notificationService = notificationService;
        this.emailService = emailService;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    private record Prepared(Long reportId, ReportStats stats, String lang, String firstName, boolean useAi) {}

    /**
     * The member's report of the period starting on {@code start}. A member the AI would write for waits
     * (DEFERRED, nothing stored) while this run's AI budget is spent, unless this is the last catch-up day.
     */
    Outcome make(User member, Gym gym, ReportPeriod period, LocalDate start, AiBudget budget, boolean lastChance) {
        LocalDate end = period.end(start);
        Optional<Prepared> prepared = tx.execute(status -> {
            if (!repository.findMembersWithReport(period, start, List.of(member.getId())).isEmpty()) return Optional.<Prepared>empty();
            ReportStats stats = statsBuilder.build(member, period, start, end);
            String lang = "hi".equals(member.getUiLanguage()) ? "hi" : "en";
            MemberProfile profile = currentMember.profileOrDefault(member);
            boolean aiWanted = !stats.empty() && Boolean.TRUE.equals(profile.getAiBuddyEnabled())
                    && gymPlanLimits.currentPlan(gym).map(p -> Boolean.TRUE.equals(p.getAiBuddyEnabled())).orElse(false);
            boolean useAi = aiWanted && budget.available(this);
            if (aiWanted && !useAi && !lastChance) {
                return Optional.of(new Prepared(null, stats, lang, null, false));
            }
            MemberReport saved = repository.save(MemberReport.builder().gymId(member.getGymId()).branchId(member.getBranchId())
                    .memberId(member.getId()).period(period).periodStart(start).periodEnd(end).language(lang)
                    .source(MemberReport.Source.RULES).stats(reports.write(stats))
                    .content(reports.write(ReportTexts.rules(stats, period, lang))).createdAt(Instant.now(clock)).build());
            if (useAi) budget.take();
            return Optional.of(new Prepared(saved.getId(), stats, lang, ReportTexts.firstName(member.getFullName()), useAi));
        });
        if (prepared.isEmpty()) return Outcome.EXISTS;
        Prepared p = prepared.get();
        if (p.reportId() == null) return Outcome.DEFERRED;

        Optional<ReportContent> written = p.useAi() ? askAi(gym, period, p) : Optional.empty();
        tx.executeWithoutResult(status -> {
            MemberReport report = repository.findById(p.reportId()).orElseThrow();
            written.ifPresent(content -> {
                report.setContent(reports.write(content));
                report.setSource(MemberReport.Source.AI);
            });
            boolean hi = "hi".equals(p.lang());
            String title = hi ? (period == ReportPeriod.WEEK ? "आपकी साप्ताहिक रिपोर्ट तैयार है" : "आपकी मासिक रिपोर्ट तैयार है")
                    : (period == ReportPeriod.WEEK ? "Your weekly report is ready" : "Your monthly report is ready");
            String message = hi ? "Pulsy ने बताया क्या अच्छा रहा और आगे के तीन काम।" : "Pulsy looked at your numbers: what went well and three things to do next.";
            notificationService.notify(member, NotificationType.REPORT_READY, title, message, "REPORT:" + report.getId(), false);
        });
        return written.isPresent() ? Outcome.AI : Outcome.RULES;
    }

    /** The AI's text when it answers with valid JSON; empty on any failure (the rules text stays). */
    private Optional<ReportContent> askAi(Gym gym, ReportPeriod period, Prepared p) {
        try {
            AiClient.AiReply reply = aiClient.generate(new AiClient.AiRequest(ReportTexts.systemPrompt(gym.getName(), period, p.lang()),
                    List.of(), ReportTexts.userMessage(p.firstName(), period, p.stats()), true, properties.aiMaxOutputTokens()));
            Optional<ReportContent> content = ReportTexts.parse(reply == null ? null : reply.text());
            if (content.isEmpty()) log.info("AI report {} did not pass the schema check; keeping the rules text", p.reportId());
            return content;
        } catch (AiClient.AiUnavailableException e) {
            log.info("AI unavailable for report {}: {}", p.reportId(), e.getMessage());
        } catch (RuntimeException e) {
            log.warn("AI report {} failed: {}", p.reportId(), e.getClass().getSimpleName());
        }
        return Optional.empty();
    }

    boolean platformAiLeft() {
        LocalDate day = PlatformTime.today(clock);
        return aiProperties.configured()
                && aiUsageRepository.usedByAllOn(day, day.atStartOfDay(ZoneOffset.UTC).toInstant()) < aiProperties.globalDailyCap();
    }

    /**
     * Emails the gym's pending reports of the last 7 days, at most {@code limit}: SKIPPED without an email
     * address, with the setting off or for a member no longer active; FAILED when the provider refuses.
     *
     * @return how many emails were attempted
     */
    int sendPending(String gymName, int limit) {
        if (limit <= 0) return 0;
        Instant since = Instant.now(clock).minus(7, ChronoUnit.DAYS);
        List<MemberReport> pending = tx.execute(status -> repository.findPendingEmails(since, PageRequest.of(0, limit)));
        int attempted = 0;
        for (MemberReport r : pending) {
            Mail mail = tx.execute(status -> {
                MemberReport report = repository.findById(r.getId()).orElseThrow();
                User member = userRepository.findById(report.getMemberId()).orElse(null);
                if (member == null || member.getEmail() == null || !"ACTIVE".equals(member.getStatus())
                        || Boolean.FALSE.equals(currentMember.profileOrDefault(member).getReportEmailEnabled())) {
                    report.setEmailStatus(MemberReport.EmailStatus.SKIPPED);
                    return null;
                }
                MemberReportService.Pdf file = reports.render(report);
                return new Mail(member.getEmail(), ReportTexts.firstName(member.getFullName()), report.getPeriod() == ReportPeriod.MONTH,
                        report.getLanguage(), file);
            });
            if (mail == null) continue;
            // No transaction is held while the provider is called
            boolean ok = emailService.sendMemberReportNow(mail.to(), mail.firstName(), gymName, mail.monthly(), mail.lang(),
                    mail.file().fileName(), mail.file().content());
            tx.executeWithoutResult(status -> repository.findById(r.getId()).ifPresent(report -> {
                report.setEmailStatus(ok ? MemberReport.EmailStatus.SENT : MemberReport.EmailStatus.FAILED);
                report.setEmailedAt(Instant.now(clock));
            }));
            attempted++;
        }
        return attempted;
    }

    private record Mail(String to, String firstName, boolean monthly, String lang, MemberReportService.Pdf file) {}
}
