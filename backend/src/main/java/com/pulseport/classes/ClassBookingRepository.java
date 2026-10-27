package com.pulseport.classes;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface ClassBookingRepository extends JpaRepository<ClassBooking, Long> {

    /** Live bookings (not cancelled) of one occurrence in booking order. */
    @Query("SELECT b FROM ClassBooking b WHERE b.classId = :classId AND b.classDate = :date "
            + "AND b.status <> com.pulseport.classes.ClassBooking.Status.CANCELLED ORDER BY b.createdAt, b.id")
    List<ClassBooking> findLive(@Param("classId") Long classId, @Param("date") LocalDate date);

    // ---- Freeze effects (Round 1 #5, D67). Native, so the gym is explicit and the Branch Admin's branch
    // filter does not hide bookings the member made at other branches (all-branches plans). ----

    /** The member's BOOKED and WAITLISTED bookings for classes dated in [from, to]. */
    @Query(value = "SELECT * FROM class_bookings WHERE gym_id = :gymId AND member_id = :memberId "
            + "AND class_date BETWEEN :from AND :to AND status IN ('BOOKED', 'WAITLISTED') ORDER BY class_date, id", nativeQuery = true)
    List<ClassBooking> findOpenOfMember(@Param("gymId") Long gymId, @Param("memberId") Long memberId, @Param("from") LocalDate from,
                                        @Param("to") LocalDate to);

    /** Waitlisted bookings of one occurrence in booking order (the first is promoted). */
    @Query(value = "SELECT * FROM class_bookings WHERE gym_id = :gymId AND class_id = :classId AND class_date = :date "
            + "AND status = 'WAITLISTED' ORDER BY created_at, id", nativeQuery = true)
    List<ClassBooking> findWaitlist(@Param("gymId") Long gymId, @Param("classId") Long classId, @Param("date") LocalDate date);

    @Query("SELECT b FROM ClassBooking b WHERE b.classId IN :classIds AND b.classDate BETWEEN :from AND :to "
            + "AND b.status <> com.pulseport.classes.ClassBooking.Status.CANCELLED")
    List<ClassBooking> findLiveBetween(@Param("classIds") Collection<Long> classIds, @Param("from") LocalDate from,
                                       @Param("to") LocalDate to);
}
