package com.pulseport.jobs;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.PlatformTime;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.notification.EmailService;
import com.pulseport.report.MonthlyReportPdf;
import com.pulseport.report.MonthlyReportService;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Emails each ACTIVE gym's owner last month's report as a PDF (D84), on the 1st of the month in the
 * gym's time zone, or on a later day up to the 7th if the job missed the 1st. Gyms go one at a time,
 * each in its own transaction under the owner's tenant context; the gym's monthly_report_sent_for
 * makes it once per gym and month. Owners without email or gyms approved after the month are marked
 * handled and skipped; the owner can turn the report off.
 */
@Component
@Slf4j
class MonthlyReportStep implements DailyJobStep {

    static final int CATCH_UP_DAYS = 7;

    private final GymRepository gymRepository;
    private final UserRepository userRepository;
    private final MonthlyReportService reportService;
    private final MonthlyReportPdf reportPdf;
    private final EmailService emailService;
    private final Clock clock;
    private final TransactionTemplate perGym;

    MonthlyReportStep(PlatformTransactionManager transactionManager, GymRepository gymRepository, UserRepository userRepository,
                      MonthlyReportService reportService, MonthlyReportPdf reportPdf, EmailService emailService, Clock clock) {
        this.gymRepository = gymRepository;
        this.userRepository = userRepository;
        this.reportService = reportService;
        this.reportPdf = reportPdf;
        this.emailService = emailService;
        this.clock = clock;
        this.perGym = new TransactionTemplate(transactionManager);
        this.perGym.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public String name() {
        return "MONTHLY_REPORTS";
    }

    @Override
    public int order() {
        return 950;
    }

    /** The prepared email, sent after the gym's transaction commits. */
    private record Mail(String to, String ownerName, String gymName, String monthLabel, String lang, String fileName, byte[] pdf) {}

    @Override
    public StepResult run(LocalDate today) {
        List<Gym> gyms = gymRepository.findMonthlyReportCandidates(YearMonth.from(today).minusMonths(1).toString());
        int changed = 0;
        int skipped = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();
        TenantContext.TenantData caller = TenantContext.get();
        for (Gym gym : gyms) {
            // The job's date in the gym's zone: the platform date (Asia/Kolkata) moved by the zones' date difference now
            long shift = ChronoUnit.DAYS.between(PlatformTime.today(clock), LocalDate.now(clock.withZone(ZoneId.of(gym.getTimezone()))));
            LocalDate local = today.plusDays(shift);
            YearMonth month = YearMonth.from(local).minusMonths(1);
            if (local.getDayOfMonth() > CATCH_UP_DAYS || month.toString().equals(gym.getMonthlyReportSentFor())) {
                skipped++;
                continue;
            }
            try {
                User owner = userRepository.findByGymIdAndRole(gym.getId(), Role.GYM_OWNER).orElse(null);
                TenantContext.set(owner == null ? null : owner.getId(), Role.GYM_OWNER, gym.getId(), null);
                Mail mail = perGym.execute(tx -> prepare(gym.getId(), owner, month));
                if (mail == null) {
                    skipped++;
                } else {
                    emailService.sendMonthlyReport(mail.to(), mail.ownerName(), mail.gymName(), mail.monthLabel(), mail.lang(),
                            mail.fileName(), mail.pdf());
                    changed++;
                }
            } catch (RuntimeException e) {
                log.error("Daily job step {} failed for gym {}", name(), gym.getId(), e);
                failed++;
                if (errors.size() < StepResult.MAX_ERRORS) {
                    errors.add("gym " + gym.getId() + ": " + e.getClass().getSimpleName() + ": " + e.getMessage());
                }
            } finally {
                if (caller == null) TenantContext.clear();
                else TenantContext.set(caller);
            }
        }
        return new StepResult(name(), gyms.size(), changed, skipped, failed, List.copyOf(errors));
    }

    /** Marks the month handled and builds the email, or returns null when there is nothing to send. */
    private Mail prepare(Long gymId, User owner, YearMonth month) {
        Gym gym = gymRepository.findById(gymId).orElseThrow();
        if (month.toString().equals(gym.getMonthlyReportSentFor())) return null;
        gym.setMonthlyReportSentFor(month.toString());
        ZoneId zone = ZoneId.of(gym.getTimezone());
        boolean approvedAfter = gym.getApprovedAt() != null
                && gym.getApprovedAt().isAfter(month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant());
        if (owner == null || owner.getEmail() == null || approvedAfter) return null;
        String lang = "hi".equals(owner.getUiLanguage()) ? "hi" : "en";
        byte[] pdf = reportPdf.render(reportService.build(month), lang);
        String code = gym.getGymCode() != null ? gym.getGymCode() : "gym-" + gym.getId();
        String fileName = ("syno-" + code + "-report-" + month + ".pdf").toLowerCase(Locale.ROOT);
        return new Mail(owner.getEmail(), owner.getFullName(), gym.getName(), MonthlyReportPdf.monthLabel(month, lang), lang, fileName, pdf);
    }
}
