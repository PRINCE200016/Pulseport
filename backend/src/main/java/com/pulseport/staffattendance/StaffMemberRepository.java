package com.pulseport.staffattendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StaffMemberRepository extends JpaRepository<StaffMember, Long> {

    @Query("SELECT s FROM StaffMember s WHERE (:branchId IS NULL OR s.branchId = :branchId) ORDER BY s.active DESC, s.name ASC")
    List<StaffMember> findForStaff(@Param("branchId") Long branchId);

    boolean existsByUserId(Long userId);

    boolean existsByTrainerId(Long trainerId);
}
