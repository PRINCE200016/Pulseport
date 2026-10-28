package com.pulseport.money;

import com.pulseport.common.ApiResponse;
import com.pulseport.common.PageResponse;
import com.pulseport.money.dto.ExpenseDtos.ExpenseDto;
import com.pulseport.money.dto.ExpenseDtos.ExpenseRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;

@RestController
@RequestMapping("/api/v1/owner/expenses")
@PreAuthorize("hasRole('GYM_OWNER')")
@RequiredArgsConstructor
@Tag(name = "Owner - expenses", description = "Expenses for the profit view of the money dashboard (D83, feature MONEY_DASHBOARD)")
public class ExpenseController {

    private static final String GATE = " Needs MONEY_DASHBOARD on the gym's plan (else 403 FEATURE_NOT_IN_PLAN).";

    private final ExpenseService expenseService;

    @GetMapping
    @Operation(summary = "List expenses",
            description = "month as YYYY-MM (default this month), or from and to (dates, both inclusive). branchId: that branch's "
                    + "expenses only (another gym's is 404); gymWide=true: gym-wide expenses only. Newest first by default; "
                    + "sort by expenseDate, amount, category or createdAt." + GATE)
    public ApiResponse<PageResponse<ExpenseDto>> list(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long branchId,
            @RequestParam(defaultValue = "false") boolean gymWide,
            @RequestParam(required = false) ExpenseCategory category,
            @PageableDefault(size = 20) Pageable pageable) {
        return ApiResponse.success(expenseService.list(month, from, to, branchId, gymWide, category, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record an expense",
            description = "branchId null: gym-wide. The date may not be in the future (gym time zone). Audited (EXPENSE_CREATED)." + GATE)
    public ApiResponse<ExpenseDto> create(@Valid @RequestBody ExpenseRequest request) {
        return ApiResponse.success(expenseService.create(request), "Expense recorded");
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edit an expense", description = "Replaces every field. Audited (EXPENSE_UPDATED)." + GATE)
    public ApiResponse<ExpenseDto> update(@PathVariable Long id, @Valid @RequestBody ExpenseRequest request) {
        return ApiResponse.success(expenseService.update(id, request), "Expense updated");
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete an expense", description = "Audited (EXPENSE_DELETED)." + GATE)
    public ApiResponse<Void> delete(@PathVariable Long id) {
        expenseService.delete(id);
        return ApiResponse.success(null, "Expense deleted");
    }
}
