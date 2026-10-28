import { useEffect, useMemo } from 'react';
import { Outlet, useNavigate, useParams } from 'react-router-dom';
import dayjs from 'dayjs';
import { App, Button, Select } from 'antd';
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Controller, useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { http, type Page, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { ListCard, PageHeader } from '../../components/ui/Page';
import { DataTable, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, DateField, FieldShell, FormAlert, NumberField, SelectField, TextAreaField } from '../../components/form/form';
import { DateInput } from '../../components/form/DateInput';
import { FeatureGate } from '../../components/plans/features';
import { useUrlState } from '../../hooks/useUrlState';
import { formatCurrency, formatDay, formatMonth } from '../../utils/format';
import { useSheetClose } from '../owner/shared';
import { useOwnerBranches } from './api';
import './staff.css';

// Expenses (D83) are newer than the generated API types
export type ExpenseCategory = 'RENT' | 'SALARY' | 'ELECTRICITY' | 'EQUIPMENT' | 'MAINTENANCE' | 'MARKETING' | 'OTHER';
export type Expense = {
  id?: number;
  date?: string;
  branchId?: number | null;
  branchName?: string | null;
  category?: ExpenseCategory;
  amount?: number;
  note?: string | null;
  createdAt?: string;
  updatedAt?: string;
};
type ExpenseRequest = { date: string; branchId?: number; category: ExpenseCategory; amount: number; note?: string };
export type MoneyExpenses = {
  expenses?: number;
  profit?: number;
  gymWideExpenses?: number | null;
  expenseCategories?: { category?: ExpenseCategory; amount?: number }[];
  salaryExpenses?: number;
  payrollSalaryDue?: number | null;
};
type Dashboard = Schemas['MoneyDashboardDto'] & MoneyExpenses;

export const EXPENSE_CATEGORIES: ExpenseCategory[] = ['RENT', 'SALARY', 'ELECTRICITY', 'EQUIPMENT', 'MAINTENANCE', 'MARKETING', 'OTHER'];
const LIST = '/owner/expenses';
/** The branch filter's value for expenses that belong to the whole gym (branchId null). */
const GYM_WIDE = 'gym';
const AMOUNT = /^\d{1,8}(\.\d{1,2})?$/;
const thisMonth = () => dayjs().format('YYYY-MM');

export const expenseKeys = { all: ['owner', 'expenses'] as const };

/** /owner/expenses (#17, D83): what the gym spent, so the money dashboard can show profit. */
export const ExpensesPage = () => (
  <FeatureGate feature="MONEY_DASHBOARD">
    <Expenses />
  </FeatureGate>
);

const Expenses = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['month', 'scope', 'category'] as const);
  const month = values.month || thisMonth();
  const { scope, category } = values;
  const branches = useOwnerBranches(true);
  const branchId = scope && scope !== GYM_WIDE ? scope : undefined;
  const query = usePagedQuery<Expense>({
    queryKey: [...expenseKeys.all, 'list', month, scope, category],
    fetchPage: (p) =>
      http.get<Page<Expense>>('/owner/expenses', {
        month,
        branchId,
        gymWide: scope === GYM_WIDE ? true : undefined,
        category: category || undefined,
        page: p,
        size: 20,
      }),
    page,
    accumulate: compact,
  });
  // The month's total in this view comes from the money dashboard (D83)
  const money = useQuery({
    queryKey: ['staff', 'money', month, branchId ?? ''],
    queryFn: () => http.get<Dashboard>('/owner/money', { month, branchId }),
  });
  const total = useMemo(() => {
    const d = money.data;
    if (!d) return null;
    if (category) {
      if (scope) return null;
      return d.expenseCategories?.find((c) => c.category === category)?.amount ?? 0;
    }
    return scope === GYM_WIDE ? d.gymWideExpenses : d.expenses;
  }, [money.data, scope, category]);

  const addButton = (
    <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate('new')}>
      {t('staff.expenses.add')}
    </Button>
  );
  const scopeOptions = [
    { value: '', label: t('staff.expenses.allBranches') },
    { value: GYM_WIDE, label: t('staff.expenses.gymWide') },
    ...(branches.data?.items ?? []).map((b) => ({ value: String(b.id), label: b.name ?? '' })),
  ];
  const where = (e: Expense) => e.branchName ?? t('staff.expenses.gymWide');
  const filtered = !!(scope || category);

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.expenses.title')} subtitle={t('staff.expenses.subtitle')} actions={compact ? undefined : addButton} />
      <div className="pp-expense-filters">
        <div className="pp-field">
          <label className="pp-field__label" htmlFor="pp-expense-month">
            {t('staff.money.month')}
          </label>
          <DateInput
            id="pp-expense-month"
            picker="month"
            value={month}
            allowClear={false}
            max={thisMonth()}
            onChange={(v) => v && set({ month: v === thisMonth() ? null : v })}
          />
        </div>
        <div className="pp-field">
          <label className="pp-field__label" htmlFor="pp-expense-scope">
            {t('staff.expenses.where')}
          </label>
          <Select
            id="pp-expense-scope"
            value={scope}
            loading={branches.isLoading}
            onChange={(v: string) => set({ scope: v || null })}
            options={scopeOptions}
            popupMatchSelectWidth={false}
          />
        </div>
      </div>
      <CategoryChips value={category} onChange={(v) => set({ category: v || null })} />
      {total != null && (
        <p className="pp-expense-total" aria-live="polite">
          {t('staff.expenses.total', { amount: formatCurrency(total), month: formatMonth(month) })}
        </p>
      )}
      <DataTable<Expense>
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        caption={t('staff.expenses.title')}
        onRowClick={(row) => navigate(String(row.id))}
        empty={
          filtered
            ? { title: t('staff.expenses.emptyFiltered') }
            : { title: t('staff.expenses.empty'), description: t('staff.expenses.emptyHint'), action: compact ? undefined : addButton }
        }
        columns={[
          { title: t('staff.expenses.date'), dataIndex: 'date', render: (d: string) => formatDay(d) },
          { title: t('staff.expenses.category'), dataIndex: 'category', render: (c: ExpenseCategory) => t(`staff.expenses.categories.${c}`) },
          { title: t('staff.expenses.where'), key: 'where', render: (_: unknown, row) => where(row) },
          { title: t('staff.expenses.note'), dataIndex: 'note', render: (n: string | null) => n || '-' },
          { title: t('staff.expenses.amount'), dataIndex: 'amount', align: 'right', render: (a: number) => formatCurrency(a) },
        ]}
        mobileRender={(row) => (
          <ListCard
            to={String(row.id)}
            title={t(`staff.expenses.categories.${row.category}`)}
            status={<span className="pp-stat">{formatCurrency(row.amount)}</span>}
            meta={[formatDay(row.date), where(row)].join(' · ')}
            keyValue={row.note || undefined}
          />
        )}
      />
      {compact && <StickyActionBar>{addButton}</StickyActionBar>}
      <Outlet />
    </div>
  );
};

/** One tap per category; tapping the chosen one again shows every category. */
const CategoryChips = ({ value, onChange }: { value: string; onChange: (v: string) => void }) => {
  const { t } = useTranslation();
  return (
    <div className="pp-category-chips" role="group" aria-label={t('staff.expenses.category')}>
      <button type="button" className="pp-category-chip pp-pressable" aria-pressed={!value} onClick={() => onChange('')}>
        {t('filters.all')}
      </button>
      {EXPENSE_CATEGORIES.map((c) => (
        <button key={c} type="button" className="pp-category-chip pp-pressable" aria-pressed={value === c} onClick={() => onChange(value === c ? '' : c)}>
          {t(`staff.expenses.categories.${c}`)}
        </button>
      ))}
    </div>
  );
};

type Values = { date: string; where: string; category?: ExpenseCategory; amount?: number; note?: string };

const useExpenseSchema = () => {
  const { t } = useTranslation();
  return useMemo(
    () =>
      z.object({
        date: z
          .string({ required_error: t('form.required') })
          .min(1, t('form.required'))
          .refine((d) => !dayjs(d).isAfter(dayjs(), 'day'), t('staff.expenses.noFuture')),
        where: z.string(),
        category: z.enum(EXPENSE_CATEGORIES as [ExpenseCategory, ...ExpenseCategory[]], { required_error: t('staff.expenses.chooseCategory') }),
        amount: z
          .number({ required_error: t('form.required'), invalid_type_error: t('form.required') })
          .min(0.01, t('staff.expenses.amountRule'))
          .refine((v) => AMOUNT.test(String(v)), t('staff.expenses.amountRule')),
        note: z.string().trim().max(300, t('owner.form.maxLength', { max: 300 })).optional(),
      }),
    [t],
  );
};

const toRequest = (v: Values): ExpenseRequest => ({
  date: v.date,
  branchId: v.where === GYM_WIDE ? undefined : Number(v.where),
  category: v.category!,
  amount: v.amount!,
  note: v.note?.trim() || undefined,
});

/** /owner/expenses/new and /owner/expenses/:id (the row comes from the list already loaded; there is no GET by id). */
export const ExpenseSheet = () => {
  const { id } = useParams();
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const editing = id
    ? queryClient
        .getQueriesData<Page<Expense>>({ queryKey: [...expenseKeys.all, 'list'] })
        .flatMap(([, data]) => data?.items ?? [])
        .find((e) => e.id === Number(id))
    : undefined;
  const missing = !!id && !editing;
  // A reload loses the row: back to the list instead of an empty form
  useEffect(() => {
    if (missing) navigate(LIST, { replace: true });
  }, [missing, navigate]);
  if (missing) return null;
  return <ExpenseForm expense={editing ?? null} />;
};

const ExpenseForm = ({ expense }: { expense: Expense | null }) => {
  const { t } = useTranslation();
  const { message, modal } = App.useApp();
  const queryClient = useQueryClient();
  const sheet = useSheetClose(LIST);
  const branches = useOwnerBranches(true);
  const schema = useExpenseSchema();
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: expense
      ? { date: expense.date, where: expense.branchId != null ? String(expense.branchId) : GYM_WIDE, category: expense.category, amount: expense.amount, note: expense.note ?? '' }
      : { date: dayjs().format('YYYY-MM-DD'), where: GYM_WIDE, note: '' },
  });
  const done = (key: string) => {
    void queryClient.invalidateQueries({ queryKey: expenseKeys.all });
    void queryClient.invalidateQueries({ queryKey: ['staff', 'money'] });
    void message.success(t(key));
    sheet.closeAfterSave();
  };
  const save = useMutation({
    mutationFn: (v: Values) =>
      expense ? http.put<Expense>(`/owner/expenses/${expense.id}`, toRequest(v)) : http.post<Expense>('/owner/expenses', toRequest(v)),
    onSuccess: () => done(expense ? 'staff.expenses.saved' : 'staff.expenses.added'),
    onError: (error) => applyServerErrors(error, form.setError),
  });
  const remove = useMutation({
    mutationFn: () => http.delete(`/owner/expenses/${expense!.id}`),
    onSuccess: () => done('staff.expenses.deleted'),
  });
  const confirmDelete = () =>
    modal.confirm({
      title: t('staff.expenses.deleteTitle'),
      content: t('staff.expenses.deleteBody', { amount: formatCurrency(expense?.amount), date: formatDay(expense?.date) }),
      okText: t('staff.expenses.delete'),
      cancelText: t('common.cancel'),
      okButtonProps: { danger: true },
      onOk: () => remove.mutateAsync().catch(() => undefined),
    });
  const submit = form.handleSubmit((v) => save.mutate(v));
  const title = expense ? t('staff.expenses.editTitle') : t('staff.expenses.add');

  return (
    <ResponsiveSheet
      title={title}
      onClose={sheet.close}
      dirty={form.formState.isDirty && !sheet.saved}
      footer={
        <>
          <Button size="large" onClick={sheet.close}>
            {t('common.cancel')}
          </Button>
          <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
            {expense ? t('staff.expenses.save') : t('staff.expenses.add')}
          </Button>
        </>
      }
    >
      <form onSubmit={submit} noValidate className="pp-form-stack">
        <NumberField control={form.control} name="amount" label={t('staff.expenses.amount')} min={0.01} step={0.01} decimal prefix="₹" />
        <Controller
          control={form.control}
          name="category"
          render={({ field, fieldState }) => (
            <FieldShell label={t('staff.expenses.category')} error={fieldState.error?.message}>
              {({ describedBy }) => (
                <div className="pp-category-chips" role="radiogroup" aria-label={t('staff.expenses.category')} aria-describedby={describedBy}>
                  {EXPENSE_CATEGORIES.map((c) => (
                    <button
                      key={c}
                      type="button"
                      role="radio"
                      aria-checked={field.value === c}
                      className="pp-category-chip pp-pressable"
                      onClick={() => field.onChange(c)}
                    >
                      {t(`staff.expenses.categories.${c}`)}
                    </button>
                  ))}
                </div>
              )}
            </FieldShell>
          )}
        />
        <DateField control={form.control} name="date" label={t('staff.expenses.date')} maxDate={dayjs().format('YYYY-MM-DD')} />
        <SelectField
          control={form.control}
          name="where"
          label={t('staff.expenses.where')}
          hint={t('staff.expenses.whereHint')}
          loading={branches.isLoading}
          options={[
            { value: GYM_WIDE, label: t('staff.expenses.gymWide') },
            ...(branches.data?.items ?? []).map((b) => ({ value: String(b.id), label: b.name ?? '' })),
          ]}
        />
        <TextAreaField control={form.control} name="note" label={t('staff.expenses.note')} required={false} maxLength={300} />
        <FormAlert>{remove.error ? toApiError(remove.error).message : null}</FormAlert>
        {expense && (
          <Button danger type="text" icon={<DeleteOutlined />} loading={remove.isPending} onClick={confirmDelete} className="pp-expense-delete">
            {t('staff.expenses.delete')}
          </Button>
        )}
        <button type="submit" hidden />
      </form>
    </ResponsiveSheet>
  );
};
