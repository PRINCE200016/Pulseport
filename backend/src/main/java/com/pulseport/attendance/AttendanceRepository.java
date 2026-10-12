package com.pulseport.attendance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    Page<Attendance> findByCheckInAtGreaterThanEqualAndCheckInAtLessThan(Instant from, Instant to, Pageable pageable);

    Page<Attendance> findByBranchIdAndCheckInAtGreaterThanEqualAndCheckInAtLessThan(Long branchId, Instant from, Instant to,
                                                                                   Pageable pageable);

    Page<Attendance> findByMemberId(Long memberId, Pageable pageable);

    boolean existsByMemberIdAndCheckOutAtIsNullAndCheckInAtGreaterThanEqual(Long memberId, Instant from);
}
