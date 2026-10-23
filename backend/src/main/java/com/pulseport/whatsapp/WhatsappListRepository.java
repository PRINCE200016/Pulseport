package com.pulseport.whatsapp;

import com.pulseport.auth.User;
import com.pulseport.membership.MemberMembership;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

/**
 * The two M7.11 lists that no other screen has: lapsed members and birthdays. Like the renewals list
 * (D30), scope is the member's CURRENT branch: the users join carries the Branch Admin's filter and
 * branchId narrows on u.branchId.
 */
public interface WhatsappListRepository extends Repository<MemberMembership, Long> {

    /**
     * Each ACTIVE member's latest membership if it ended in [from, to] and nothing covers today:
     * no ACTIVE membership ending today or later. Most recently ended first.
     */
    @Query(value = "SELECT m FROM MemberMembership m, User u WHERE u.id = m.memberId AND u.status = 'ACTIVE' "
            + "AND m.status IN (com.pulseport.membership.MembershipStatus.ACTIVE, com.pulseport.membership.MembershipStatus.EXPIRED) "
            + "AND m.endDate BETWEEN :from AND :to AND (:branchId IS NULL OR u.branchId = :branchId) "
            + "AND NOT EXISTS (SELECT n.id FROM MemberMembership n WHERE n.memberId = m.memberId "
            + "AND n.status = com.pulseport.membership.MembershipStatus.ACTIVE AND n.endDate >= :today) "
            + "AND NOT EXISTS (SELECT k.id FROM MemberMembership k WHERE k.memberId = m.memberId "
            + "AND k.status IN (com.pulseport.membership.MembershipStatus.ACTIVE, com.pulseport.membership.MembershipStatus.EXPIRED) "
            + "AND (k.endDate > m.endDate OR (k.endDate = m.endDate AND k.id > m.id)))",
            countQuery = "SELECT COUNT(m) FROM MemberMembership m, User u WHERE u.id = m.memberId AND u.status = 'ACTIVE' "
                    + "AND m.status IN (com.pulseport.membership.MembershipStatus.ACTIVE, com.pulseport.membership.MembershipStatus.EXPIRED) "
                    + "AND m.endDate BETWEEN :from AND :to AND (:branchId IS NULL OR u.branchId = :branchId) "
                    + "AND NOT EXISTS (SELECT n.id FROM MemberMembership n WHERE n.memberId = m.memberId "
                    + "AND n.status = com.pulseport.membership.MembershipStatus.ACTIVE AND n.endDate >= :today) "
                    + "AND NOT EXISTS (SELECT k.id FROM MemberMembership k WHERE k.memberId = m.memberId "
                    + "AND k.status IN (com.pulseport.membership.MembershipStatus.ACTIVE, com.pulseport.membership.MembershipStatus.EXPIRED) "
                    + "AND (k.endDate > m.endDate OR (k.endDate = m.endDate AND k.id > m.id)))")
    Page<MemberMembership> findLapsed(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("today") LocalDate today,
                                      @Param("branchId") Long branchId, Pageable pageable);

    /**
     * ACTIVE members born on month/day. leapDay also includes 29 February (used on 28 February of a
     * non-leap year, so those members still get a birthday).
     */
    @Query(value = "SELECT u FROM User u, com.pulseport.member.MemberProfile p WHERE p.userId = u.id "
            + "AND u.role = com.pulseport.security.Role.MEMBER AND u.status = 'ACTIVE' AND p.dateOfBirth IS NOT NULL "
            + "AND (:branchId IS NULL OR u.branchId = :branchId) "
            + "AND ((EXTRACT(MONTH FROM p.dateOfBirth) = :month AND EXTRACT(DAY FROM p.dateOfBirth) = :day) "
            + "OR (:leapDay = TRUE AND EXTRACT(MONTH FROM p.dateOfBirth) = 2 AND EXTRACT(DAY FROM p.dateOfBirth) = 29))",
            countQuery = "SELECT COUNT(u) FROM User u, com.pulseport.member.MemberProfile p WHERE p.userId = u.id "
                    + "AND u.role = com.pulseport.security.Role.MEMBER AND u.status = 'ACTIVE' AND p.dateOfBirth IS NOT NULL "
                    + "AND (:branchId IS NULL OR u.branchId = :branchId) "
                    + "AND ((EXTRACT(MONTH FROM p.dateOfBirth) = :month AND EXTRACT(DAY FROM p.dateOfBirth) = :day) "
                    + "OR (:leapDay = TRUE AND EXTRACT(MONTH FROM p.dateOfBirth) = 2 AND EXTRACT(DAY FROM p.dateOfBirth) = 29))")
    Page<User> findBirthdays(@Param("month") int month, @Param("day") int day, @Param("leapDay") boolean leapDay,
                             @Param("branchId") Long branchId, Pageable pageable);
}
