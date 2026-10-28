package com.pulseport.money;

import com.pulseport.audit.Audited;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.common.PageResponse;
import com.pulseport.common.SortGuard;
import com.pulseport.gym.Branch;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchService;
import com.pulseport.gym.GymRepository;
import com.pulseport.gym.PlanFeatureGuard;
import com.pulseport.money.dto.ExpenseDtos.ExpenseDto;
import com.pulseport.money.dto.ExpenseDtos.ExpenseRequest;
import com.pulseport.platform.PlanFeature;
import com.pulseport.security.TenantContext;
import com.pulseport.security.TenantGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Expenses the Gym Owner records (D83), per branch or gym-wide, feature MONEY_DASHBOARD. The money
 * dashboard subtracts them from what was collected; payroll is never subtracted on its own.
 */
@Service
@RequiredArgsConstructor
public class ExpenseService {

    private static final Set<String> SORTS = Set.of("expenseDate", "amount", "category", "createdAt", "id");

    private final ExpenseRepository expenseRepository;
    private final BranchRepository branchRepository;
    private final BranchService branchService;
    private final GymRepository gymRepository;
    private final PlanFeatureGuard planFeatureGuard;
    private final TenantGuard tenantGuard;
    private final Clock clock;

    /**
     * month (default this month) or from/to; branchId narrows to one branch's expenses, gymWide to
     * gym-wide ones. Newest first unless sorted.
     */
    @Transactional(readOnly = true)
    public PageResponse<ExpenseDto> list(YearMonth month, LocalDate from, LocalDate to, Long branchId, boolean gymWide,
                                         ExpenseCategory category, Pageable pageable) {
        requireFeature();
        if (branchId != null) branchService.scopedBranch(branchId);
        if (from == null || to == null) {
            YearMonth m = month != null ? month : YearMonth.from(today());
            from = from != null ? from : m.atDay(1);
            to = to != null ? to : m.atEndOfMonth();
        }
        if (to.isBefore(from)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "to must not be before from");
        }
        Pageable safe = SortGuard.allow(pageable, SORTS);
        if (safe.getSort().isUnsorted()) {
            safe = PageRequest.of(safe.getPageNumber(), safe.getPageSize(), Sort.by(Sort.Direction.DESC, "expenseDate", "id"));
        }
        Page<Expense> page = expenseRepository.search(from, to, branchId, gymWide, category, safe);
        Map<Long, String> names = branchNames(page.getContent().stream().map(Expense::getBranchId).toList());
        return PageResponse.from(page, page.getContent().stream().map(e -> toDto(e, names)).toList());
    }

    @Transactional
    @Audited(action = "EXPENSE_CREATED", targetType = "EXPENSE", targetId = "#result.id()",
            details = "{date: #result.date().toString(), branchId: #result.branchId(), category: #result.category(), amount: #result.amount()}")
    public ExpenseDto create(ExpenseRequest request) {
        requireFeature();
        Expense expense = Expense.builder().gymId(TenantContext.getGymId()).createdBy(TenantContext.getUserId()).build();
        apply(expense, request);
        expense = expenseRepository.save(expense);
        return toDto(expense, branchNames(List.of(Objects.requireNonNullElse(expense.getBranchId(), -1L))));
    }

    @Transactional
    @Audited(action = "EXPENSE_UPDATED", targetType = "EXPENSE", targetId = "#id",
            details = "{date: #result.date().toString(), branchId: #result.branchId(), category: #result.category(), amount: #result.amount()}")
    public ExpenseDto update(Long id, ExpenseRequest request) {
        requireFeature();
        Expense expense = find(id);
        apply(expense, request);
        expense.setUpdatedAt(Instant.now(clock));
        return toDto(expense, branchNames(List.of(Objects.requireNonNullElse(expense.getBranchId(), -1L))));
    }

    @Transactional
    @Audited(action = "EXPENSE_DELETED", targetType = "EXPENSE", targetId = "#id")
    public void delete(Long id) {
        requireFeature();
        expenseRepository.delete(find(id));
    }

    private void apply(Expense expense, ExpenseRequest request) {
        if (request.date().isAfter(today())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "The expense date cannot be in the future");
        }
        Branch branch = request.branchId() == null ? null : branchService.scopedBranch(request.branchId());
        expense.setBranchId(branch == null ? null : branch.getId());
        expense.setExpenseDate(request.date());
        expense.setCategory(request.category());
        expense.setAmount(request.amount());
        String note = request.note() == null ? null : request.note().strip();
        expense.setNote(note == null || note.isEmpty() ? null : note);
    }

    private Expense find(Long id) {
        return tenantGuard.check(expenseRepository.findById(id).orElse(null), Expense::getGymId);
    }

    private ExpenseDto toDto(Expense e, Map<Long, String> branchNames) {
        return new ExpenseDto(e.getId(), e.getExpenseDate(), e.getBranchId(), e.getBranchId() == null ? null : branchNames.get(e.getBranchId()),
                e.getCategory(), e.getAmount(), e.getNote(), e.getCreatedAt(), e.getUpdatedAt());
    }

    private Map<Long, String> branchNames(Collection<Long> ids) {
        List<Long> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        return wanted.isEmpty() ? Map.of()
                : branchRepository.findAllById(wanted).stream().collect(Collectors.toMap(Branch::getId, Branch::getName));
    }

    private LocalDate today() {
        String zone = gymRepository.findById(TenantContext.getGymId()).map(g -> g.getTimezone()).orElse("Asia/Kolkata");
        return LocalDate.now(clock.withZone(ZoneId.of(zone)));
    }

    private void requireFeature() {
        planFeatureGuard.require(TenantContext.getGymId(), PlanFeature.MONEY_DASHBOARD);
    }
}
