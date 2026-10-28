package com.pulseport.money;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

/** Expenses (D83); tenant-filtered by Hibernate. */
public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    /** gymWide true: only gym-wide expenses; else branchId narrows to one branch (null: all). */
    @Query("SELECT e FROM Expense e WHERE e.expenseDate BETWEEN :from AND :to "
            + "AND (:gymWide = false OR e.branchId IS NULL) AND (:branchId IS NULL OR e.branchId = :branchId) "
            + "AND (:category IS NULL OR e.category = :category)")
    Page<Expense> search(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("branchId") Long branchId,
                         @Param("gymWide") boolean gymWide, @Param("category") ExpenseCategory category, Pageable pageable);

    /** Expenses dated in [from, to]; branchId narrows to that branch's own expenses (gym-wide ones left out). */
    @Query("SELECT e FROM Expense e WHERE e.expenseDate BETWEEN :from AND :to AND (:branchId IS NULL OR e.branchId = :branchId) "
            + "ORDER BY e.expenseDate, e.id")
    List<Expense> findBetween(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("branchId") Long branchId);
}
