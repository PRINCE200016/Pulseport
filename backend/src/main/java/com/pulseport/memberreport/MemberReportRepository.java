package com.pulseport.memberreport;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/** Member reports (D97); tenant-filtered by Hibernate, members read their own by member id. */
public interface MemberReportRepository extends JpaRepository<MemberReport, Long> {

    Page<MemberReport> findByMemberId(Long memberId, Pageable pageable);

    Page<MemberReport> findByMemberIdAndPeriod(Long memberId, ReportPeriod period, Pageable pageable);

    /** Members of {@code memberIds} that already have the report of this period. */
    @Query("SELECT r.memberId FROM MemberReport r WHERE r.period = :period AND r.periodStart = :start AND r.memberId IN :memberIds")
    Set<Long> findMembersWithReport(@Param("period") ReportPeriod period, @Param("start") LocalDate start,
                                    @Param("memberIds") Collection<Long> memberIds);

    /** Reports still to email, oldest first, made since {@code since}. */
    @Query("SELECT r FROM MemberReport r WHERE r.emailStatus = com.pulseport.memberreport.MemberReport.EmailStatus.PENDING "
            + "AND r.createdAt >= :since ORDER BY r.createdAt, r.id")
    List<MemberReport> findPendingEmails(@Param("since") Instant since, Pageable pageable);
}
