package com.pulseport.memberreport;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulseport.auth.User;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.PublicUrls;
import com.pulseport.gym.Gym;
import com.pulseport.gym.GymRepository;
import com.pulseport.member.CurrentMember;
import com.pulseport.member.MemberProfile;
import com.pulseport.memberreport.MemberReportDtos.LinkDto;
import com.pulseport.memberreport.MemberReportDtos.ReportDto;
import com.pulseport.memberreport.MemberReportDtos.SettingsDto;
import com.pulseport.memberreport.MemberReportDtos.SummaryDto;
import com.pulseport.membership.ReceiptLinks;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

/**
 * The member's own reports from Pulsy (D97): list, detail, PDF, a short-lived PDF link (the receipt link
 * pattern, D70) and the report email setting. Another member's report is 404.
 */
@Service
@RequiredArgsConstructor
public class MemberReportService {

    private final MemberReportRepository repository;
    private final CurrentMember currentMember;
    private final GymRepository gymRepository;
    private final MemberReportPdf pdf;
    private final ReceiptLinks links;
    private final PublicUrls publicUrls;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    /** A rendered report PDF and its file name. */
    public record Pdf(String fileName, byte[] content) {}

    @Transactional(readOnly = true)
    public PageResponse<SummaryDto> mine(ReportPeriod period, Pageable pageable) {
        User member = currentMember.user();
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "periodStart").and(Sort.by(Sort.Direction.DESC, "id")));
        Page<MemberReport> page = period == null ? repository.findByMemberId(member.getId(), newestFirst)
                : repository.findByMemberIdAndPeriod(member.getId(), period, newestFirst);
        return PageResponse.from(page, page.getContent().stream().map(r -> {
            ReportStats s = stats(r);
            return new SummaryDto(r.getId(), r.getPeriod(), r.getPeriodStart(), r.getPeriodEnd(), r.getSource(), r.getLanguage(),
                    r.getCreatedAt(), s.visitDays(), s.workouts().sessions(), s.xp().earned());
        }).toList());
    }

    @Transactional(readOnly = true)
    public ReportDto mine(Long id) {
        MemberReport r = own(id);
        return new ReportDto(r.getId(), r.getPeriod(), r.getPeriodStart(), r.getPeriodEnd(), r.getSource(), r.getLanguage(),
                r.getCreatedAt(), stats(r), content(r));
    }

    @Transactional(readOnly = true)
    public Pdf myPdf(Long id) {
        return render(own(id));
    }

    @Transactional(readOnly = true)
    public LinkDto myLink(Long id) {
        MemberReport r = own(id);
        ReceiptLinks.Issued issued = links.issue(ReceiptLinks.REPORT, r.getId(), r.getGymId(), r.getLanguage());
        return new LinkDto(publicUrls.report(issued.token()), issued.expiresAt());
    }

    /** The PDF of a signed link; an unknown, altered or expired token is 404 without saying which. */
    @Transactional(readOnly = true)
    public Pdf bySignedToken(String token) {
        BusinessException gone = new BusinessException(ErrorCode.NOT_FOUND, "This report link has expired. Ask for a new one.");
        ReceiptLinks.Claim claim = links.parse(token).orElseThrow(() -> gone);
        MemberReport r = repository.findById(claim.membershipId()).orElseThrow(() -> gone);
        if (!links.verify(ReceiptLinks.REPORT, claim, r.getGymId())) throw gone;
        return render(r);
    }

    @Transactional(readOnly = true)
    public SettingsDto settings() {
        return new SettingsDto(!Boolean.FALSE.equals(currentMember.profileOrDefault(currentMember.user()).getReportEmailEnabled()));
    }

    @Transactional
    public SettingsDto updateSettings(boolean emailEnabled) {
        MemberProfile profile = currentMember.ensureProfile(currentMember.user());
        profile.setReportEmailEnabled(emailEnabled);
        profile.setUpdatedAt(Instant.now(clock));
        return new SettingsDto(emailEnabled);
    }

    Pdf render(MemberReport r) {
        String gymName = gymRepository.findById(r.getGymId()).map(Gym::getName).orElse("");
        byte[] bytes = pdf.render(gymName, r.getPeriod(), r.getPeriodStart(), r.getPeriodEnd(), stats(r), content(r), r.getLanguage());
        String name = ("syno-" + (r.getPeriod() == ReportPeriod.WEEK ? "weekly" : "monthly") + "-report-" + r.getPeriodStart() + ".pdf")
                .toLowerCase(Locale.ROOT);
        return new Pdf(name, bytes);
    }

    ReportStats stats(MemberReport r) {
        return read(r.getStats(), ReportStats.class);
    }

    ReportContent content(MemberReport r) {
        return read(r.getContent(), ReportContent.class);
    }

    String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot write the report", e);
        }
    }

    private <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read the report", e);
        }
    }

    private MemberReport own(Long id) {
        User member = currentMember.user();
        return repository.findById(id).filter(r -> Objects.equals(r.getMemberId(), member.getId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Report not found"));
    }
}
