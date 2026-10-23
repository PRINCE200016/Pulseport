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

    @Query("SELECT b FROM ClassBooking b WHERE b.classId IN :classIds AND b.classDate BETWEEN :from AND :to "
            + "AND b.status <> com.pulseport.classes.ClassBooking.Status.CANCELLED")
    List<ClassBooking> findLiveBetween(@Param("classIds") Collection<Long> classIds, @Param("from") LocalDate from,
                                       @Param("to") LocalDate to);
}
