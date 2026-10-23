package com.pulseport.staffattendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StaffAttendanceRepository extends JpaRepository<StaffAttendance, Long> {

    Optional<StaffAttendance> findByStaffIdAndWorkDate(Long staffId, LocalDate workDate);

    List<StaffAttendance> findByStaffIdAndWorkDateBetweenOrderByWorkDateAsc(Long staffId, LocalDate from, LocalDate to);

    @Query("SELECT a FROM StaffAttendance a WHERE a.staffId IN :staffIds AND a.workDate >= :from AND a.workDate <= :to")
    List<StaffAttendance> findForStaffBetween(@Param("staffIds") Collection<Long> staffIds, @Param("from") LocalDate from,
                                              @Param("to") LocalDate to);
}
