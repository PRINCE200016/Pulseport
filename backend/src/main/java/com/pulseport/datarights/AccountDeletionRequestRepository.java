package com.pulseport.datarights;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AccountDeletionRequestRepository extends JpaRepository<AccountDeletionRequest, Long> {

    Optional<AccountDeletionRequest> findFirstByMemberIdOrderByRequestedAtDescIdDesc(Long memberId);

    boolean existsByMemberIdAndStatus(Long memberId, DeletionRequestStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM AccountDeletionRequest r WHERE r.id = :id")
    Optional<AccountDeletionRequest> findByIdForUpdate(@Param("id") Long id);

    /**
     * Requests with their member, newest first. The tenant filters on both entities scope the rows:
     * the owner sees the gym, a Branch Admin the members currently in their branch (D5).
     */
    @Query(value = "SELECT r, u FROM AccountDeletionRequest r, User u WHERE u.id = r.memberId "
            + "AND (:status IS NULL OR r.status = :status) AND (:branchId IS NULL OR u.branchId = :branchId) "
            + "ORDER BY r.requestedAt DESC, r.id DESC",
            countQuery = "SELECT COUNT(r) FROM AccountDeletionRequest r, User u WHERE u.id = r.memberId "
                    + "AND (:status IS NULL OR r.status = :status) AND (:branchId IS NULL OR u.branchId = :branchId)")
    Page<Object[]> search(@Param("status") DeletionRequestStatus status, @Param("branchId") Long branchId, Pageable pageable);
}
