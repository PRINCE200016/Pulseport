package com.pulseport.auth;

import com.pulseport.security.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email)")
    Optional<User> findByEmailIgnoreCase(@Param("email") String email);

    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:identifier) OR u.phone = :identifier")
    Optional<User> findByEmailOrPhone(@Param("identifier") String identifier);

    boolean existsByEmailIgnoreCase(String email);

    /** Staff IDs are stored upper case (D80). */
    Optional<User> findByStaffCode(String staffCode);

    /** Staff IDs already used with this prefix, e.g. GYM0001-B02-M (D80; native: no tenant filters). */
    @Query(value = "SELECT staff_code FROM users WHERE staff_code LIKE :prefix", nativeQuery = true)
    java.util.List<String> findStaffCodesLike(@Param("prefix") String prefix);

    boolean existsByRole(Role role);

    Optional<User> findByReferralCode(String referralCode);

    Optional<User> findByGymIdAndRole(Long gymId, Role role);

    java.util.List<User> findByGymIdAndBranchIdAndRoleAndStatus(Long gymId, Long branchId, Role role, String status);

    /**
     * ACTIVE members of the caller's gym approved before {@code approvedBefore}, by id (the member reports job, D97;
     * tenant-filtered, the job runs under the gym's owner).
     */
    @Query("SELECT u FROM User u WHERE u.role = com.pulseport.security.Role.MEMBER AND u.status = 'ACTIVE' "
            + "AND u.approvedAt IS NOT NULL AND u.approvedAt < :approvedBefore ORDER BY u.id")
    java.util.List<User> findReportMembers(@Param("approvedBefore") java.time.Instant approvedBefore);

    /** Users of a role in a gym, oldest first (Platform Admin gym detail, D96). */
    java.util.List<User> findByGymIdAndRoleOrderByIdAsc(Long gymId, Role role);

    /**
     * [gymId, active, total] member counts per gym; total counts PENDING, ACTIVE and INACTIVE members
     * (Platform Admin gym list, D96: counts only). Unfiltered: the Platform Admin has no tenant filter.
     */
    @Query("SELECT u.gymId, SUM(CASE WHEN u.status = 'ACTIVE' THEN 1 ELSE 0 END), COUNT(u) FROM User u "
            + "WHERE u.role = com.pulseport.security.Role.MEMBER AND u.status IN ('PENDING', 'ACTIVE', 'INACTIVE') "
            + "AND u.gymId IN :gymIds GROUP BY u.gymId")
    java.util.List<Object[]> countMembersByGym(@Param("gymIds") java.util.Collection<Long> gymIds);

    /** [branchId, active, pending, total] member counts per branch of a gym (D96). */
    @Query("SELECT u.branchId, SUM(CASE WHEN u.status = 'ACTIVE' THEN 1 ELSE 0 END), "
            + "SUM(CASE WHEN u.status = 'PENDING' THEN 1 ELSE 0 END), COUNT(u) FROM User u "
            + "WHERE u.role = com.pulseport.security.Role.MEMBER AND u.status IN ('PENDING', 'ACTIVE', 'INACTIVE') "
            + "AND u.gymId = :gymId GROUP BY u.branchId")
    java.util.List<Object[]> countMembersByBranch(@Param("gymId") Long gymId);

    java.util.List<User> findAllByPhone(String phone);

    long countByGymIdAndRoleAndStatus(Long gymId, Role role, String status);

    /** Members with a status in the caller's scope (tenant filters), optionally one branch. */
    @Query("SELECT COUNT(u) FROM User u WHERE u.role = com.pulseport.security.Role.MEMBER AND u.status = :status "
            + "AND (:branchId IS NULL OR u.branchId = :branchId)")
    long countMembers(@Param("status") String status, @Param("branchId") Long branchId);

    /** Members approved since an instant (new members), in the caller's scope. */
    @Query("SELECT COUNT(u) FROM User u WHERE u.role = com.pulseport.security.Role.MEMBER AND u.status IN ('ACTIVE', 'INACTIVE') "
            + "AND u.approvedAt >= :since AND (:branchId IS NULL OR u.branchId = :branchId)")
    long countMembersApprovedSince(@Param("since") java.time.Instant since, @Param("branchId") Long branchId);

    /** Members approved in [from, to), in the caller's scope (branch summary, M6.1). */
    @Query("SELECT COUNT(u) FROM User u WHERE u.role = com.pulseport.security.Role.MEMBER AND u.status IN ('ACTIVE', 'INACTIVE') "
            + "AND u.approvedAt >= :from AND u.approvedAt < :to AND (:branchId IS NULL OR u.branchId = :branchId)")
    long countMembersApprovedBetween(@Param("from") java.time.Instant from, @Param("to") java.time.Instant to,
                                     @Param("branchId") Long branchId);

    /**
     * Active members of the whole gym for the max_members check. Native SQL on purpose: Hibernate
     * filters do not apply, so a Branch Admin's branch filter cannot shrink the count to one branch.
     */
    @Query(value = "SELECT COUNT(*) FROM users WHERE gym_id = :gymId AND role = 'MEMBER' AND status = 'ACTIVE'", nativeQuery = true)
    long countActiveMembersOfGym(@Param("gymId") Long gymId);

    /** Which of these lower-cased emails already belong to an account, platform-wide (native: no filters). */
    @Query(value = "SELECT LOWER(email) FROM users WHERE LOWER(email) IN (:emails)", nativeQuery = true)
    java.util.List<String> findExistingEmails(@Param("emails") java.util.Collection<String> emails);

    /** Members of the gym (any branch, not rejected) using one of these phones (D68; native: no branch filter). */
    @Query(value = "SELECT * FROM users WHERE gym_id = :gymId AND role = 'MEMBER' AND status <> 'REJECTED' AND phone IN (:phones) "
            + "ORDER BY id", nativeQuery = true)
    java.util.List<User> findMembersOfGymByPhones(@Param("gymId") Long gymId, @Param("phones") java.util.Collection<String> phones);
}
