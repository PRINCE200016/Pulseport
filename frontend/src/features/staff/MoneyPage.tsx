import { useId, useState } from 'react';
import { Link } from 'react-router-dom';
import dayjs from 'dayjs';
import { Bar, CartesianGrid, ComposedChart, Line, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { PageHeader, PageSkeleton, Section, StatCard, StatGrid } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { DownloadButton } from '../../components/ui/controls';
import { FeatureGate } from '../../components/plans/features';
import { useUrlState } from '../../hooks/useUrlState';
import { formatCompactCurrency, formatCurrency, formatMonth, formatNumber } from '../../utils/format';
import { BranchScope, TrendChart } from './components';
import './staff.css';
import { DateInput } from '../../components/form/DateInput';
import type { ExpenseCategory, MoneyExpenses } from './ExpensesPage';

// Expenses and profit (D83) are newer than the generated API types
type MonthRow = NonNullable<Schemas['MoneyDashboardDto']['trend']>[number] & { expenses?: number; profit?: number };
type BranchRow = NonNullable<Schemas['MoneyDashboardDto']['branches']>[number] & { expenses?: number; profit?: number };
type Dashboard = Omit<Schemas['MoneyDashboardDto'], 'trend' | 'branches'> & MoneyExpenses & { trend?: MonthRow[]; branches?: BranchRow[] };

/** /owner/money (M7.10): what the gym collected, where it came from and what is due next. */
export const MoneyPage = () => (
  <FeatureGate feature="MONEY_DASHBOARD">
    <Money />
  </FeatureGate>
);

const Money = () => {
  const { t } = useTranslation();
  const { values } = useUrlState(['branchId'] as const);
  const branchId = values.branchId;
  const [month, setMonth] = useState(dayjs().format('YYYY-MM'));
  const query = useQuery({
    queryKey: ['staff', 'money', month, branchId],
    queryFn: () => http.get<Dashboard>('/owner/money', { month, branchId }),
  });
  const d = query.data;
  const params = new URLSearchParams({ month, ...(branchId ? { branchId } : {}) });
  const change = d?.changePercent;
  return (
    <div className="pp-page">
      <PageHeader title={t('staff.money.title')} subtitle={t('staff.money.subtitle')} />
      <BranchScope />
      <div className="pp-field pp-month-field">
        <label className="pp-field__label" htmlFor="pp-money-month">
          {t('staff.money.month')}
        </label>
        <DateInput id="pp-money-month" picker="month" value={month} allowClear={false} max={dayjs().format('YYYY-MM')} onChange={(v) => v && setMonth(v)} />
      </div>
      {query.isLoading ? (
        <PageSkeleton variant="dashboard" />
      ) : query.error || !d ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <>
          <StatGrid>
            <StatCard label={t('staff.money.collected')} value={formatCurrency(d.total)} />
            <StatCard
              label={t('staff.money.vsLastMonth')}
              value={change == null ? '–' : `${change > 0 ? '+' : ''}${formatNumber(change)}%`}
              tone={change != null && change < 0 ? 'attention' : 'neutral'}
            />
            <StatCard label={t('staff.money.perMember')} value={formatCurrency(d.averagePerMember)} />
            <StatCard label={t('staff.money.dues')} value={formatCurrency(d.duesAmount)} />
            <StatCard label={t('staff.money.spent')} value={formatCurrency(d.expenses)} />
            <StatCard label={t('staff.money.profit')} value={formatCurrency(d.profit)} tone={d.profit != null && d.profit < 0 ? 'attention' : 'neutral'} />
          </StatGrid>
          <p className="pp-staff-card__meta">
            {t('staff.money.split', { memberships: formatCurrency(d.memberships), pt: formatCurrency(d.pt), sales: d.sales })}
            {' · '}
            {t('staff.money.lastMonth', { amount: formatCurrency(d.previousTotal) })}
          </p>

          <Section title={t('staff.money.byDay')} id="pp-money-days">
            <TrendChart
              data={(d.days ?? []).map((p) => ({ date: p.date, value: Number(p.total ?? 0) }))}
              colorVar="--pp-primary"
              label={t('staff.money.collected')}
              summary={t('staff.money.daysSummary', { amount: formatCurrency(d.total), days: d.days?.length ?? 0 })}
              formatValue={(v) => formatCurrency(v)}
              formatAxis={(v) => formatCompactCurrency(v)}
            />
          </Section>

          <Section title={t('staff.money.byMonth')} id="pp-money-trend">
            <ProfitChart rows={d.trend ?? []} />
          </Section>

          <Section title={t('staff.money.spentTitle')} id="pp-money-expenses">
            {!d.expenseCategories?.length ? (
              <p className="pp-muted">{t('staff.money.noExpenses')}</p>
            ) : (
              <ul className="pp-staff-list">
                {d.expenseCategories.map((c) => (
                  <li key={c.category} className="pp-surface pp-staff-card">
                    <div className="pp-staff-card__top">
                      <span className="pp-staff-card__title">{t(`staff.expenses.categories.${c.category as ExpenseCategory}`)}</span>
                      <span className="pp-stat">{formatCurrency(c.amount)}</span>
                    </div>
                  </li>
                ))}
              </ul>
            )}
            {d.payrollSalaryDue != null && (
              <p className="pp-staff-card__meta">
                {t('staff.money.payroll', { due: formatCurrency(d.payrollSalaryDue), recorded: formatCurrency(d.salaryExpenses) })}
              </p>
            )}
            <Link to={`/owner/expenses?month=${month}${branchId ? `&scope=${branchId}` : ''}`} className="pp-text-link">
              {t('staff.money.manageExpenses')}
            </Link>
          </Section>

          {!branchId && (d.branches?.length ?? 0) > 1 && (
            <Section title={t('staff.money.byBranch')} id="pp-money-branches">
              <ul className="pp-staff-list">
                {d.branches!.map((b) => (
                  <li key={b.branchId} className="pp-surface pp-staff-card">
                    <div className="pp-staff-card__top">
                      <span className="pp-staff-card__title">{b.branchName}</span>
                      <span className="pp-stat">{formatCurrency(b.total)}</span>
                    </div>
                    <p className="pp-staff-card__meta">
                      {t('staff.money.split', { memberships: formatCurrency(b.memberships), pt: formatCurrency(b.pt), sales: b.sales })}
                    </p>
                    <p className="pp-staff-card__meta">
                      {t('staff.money.branchProfit', { spent: formatCurrency(b.expenses), profit: formatCurrency(b.profit) })}
                    </p>
                  </li>
                ))}
              </ul>
            </Section>
          )}

          <Section title={t('staff.money.topPlans')} id="pp-money-plans">
            {!d.plans?.length ? (
              <p className="pp-muted">{t('staff.money.noSales')}</p>
            ) : (
              <ul className="pp-staff-list">
                {d.plans.map((p) => (
                  <li key={p.planId} className="pp-surface pp-staff-card">
                    <div className="pp-staff-card__top">
                      <span className="pp-staff-card__title">{p.planName}</span>
                      <span className="pp-stat">{formatCurrency(p.amount)}</span>
                    </div>
                    <p className="pp-staff-card__meta">{t('staff.money.sold', { count: p.sold })}</p>
                  </li>
                ))}
              </ul>
            )}
          </Section>

          <Section title={t('staff.money.duesTitle')} id="pp-money-dues">
            {!d.duePlans?.length ? (
              <p className="pp-muted">{t('staff.money.noDues')}</p>
            ) : (
              <>
                <p className="pp-staff-card__meta">{t('staff.money.duesLine', { count: d.duesMembers, amount: formatCurrency(d.duesAmount) })}</p>
                <ul className="pp-staff-list">
                  {d.duePlans.map((p) => (
                    <li key={p.planId} className="pp-surface pp-staff-card">
                      <div className="pp-staff-card__top">
                        <span className="pp-staff-card__title">{p.planName}</span>
                        <span className="pp-stat">{formatCurrency(p.amount)}</span>
                      </div>
                      <p className="pp-staff-card__meta">{t('staff.money.duePlanLine', { count: p.members, price: formatCurrency(p.price) })}</p>
                    </li>
                  ))}
                </ul>
              </>
            )}
          </Section>

          <p className="pp-field__hint">{t('staff.money.rule')}</p>
          <p className="pp-field__hint">{t('staff.money.profitRule')}</p>
          <DownloadButton url={`/owner/money/export?${params.toString()}`} fileName={`syno-money-${month}.xlsx`} label={t('staff.money.download')} />
        </>
      )}
    </div>
  );
};

/** Collected and spent per month as bars, profit as a line (#17, D83); a table for screen readers. */
const ProfitChart = ({ rows }: { rows: MonthRow[] }) => {
  const { t } = useTranslation();
  const id = useId();
  const data = rows.map((r) => ({ month: r.month ?? '', collected: Number(r.total ?? 0), spent: Number(r.expenses ?? 0), profit: Number(r.profit ?? 0) }));
  const series = [
    { key: 'collected', label: t('staff.money.collected'), color: 'var(--pp-primary)' },
    { key: 'spent', label: t('staff.money.spent'), color: 'var(--pp-turmeric)' },
    { key: 'profit', label: t('staff.money.profit'), color: 'var(--pp-text)' },
  ] as const;
  const labelOf: Record<string, string> = Object.fromEntries(series.map((s) => [s.key, s.label]));
  return (
    <figure className="pp-chart" aria-describedby={`${id}-summary`}>
      <ul className="pp-chart-legend" aria-hidden="true">
        {series.map((s) => (
          <li key={s.key}>
            <span className={`pp-chart-legend__mark pp-chart-legend__mark--${s.key === 'profit' ? 'line' : 'bar'}`} style={{ background: s.color }} />
            {s.label}
          </li>
        ))}
      </ul>
      <div className="pp-chart__plot" aria-hidden="true">
        <ResponsiveContainer width="100%" height="100%">
          <ComposedChart data={data} margin={{ top: 8, right: 8, left: -8, bottom: 0 }}>
            <CartesianGrid vertical={false} stroke="var(--pp-border)" />
            <XAxis
              dataKey="month"
              tickFormatter={(m: string) => formatMonth(m, true)}
              tick={{ fill: 'var(--pp-text-tertiary)', fontSize: 12 }}
              tickLine={false}
              axisLine={false}
            />
            <YAxis
              width={64}
              tickFormatter={(v: number) => formatCompactCurrency(v)}
              tick={{ fill: 'var(--pp-text-tertiary)', fontSize: 12 }}
              tickLine={false}
              axisLine={false}
            />
            <Tooltip
              cursor={{ fill: 'var(--pp-primary-soft)' }}
              labelFormatter={(m: string) => formatMonth(m)}
              formatter={(value: number, key: string) => [formatCurrency(value), labelOf[key] ?? key]}
              contentStyle={{ background: 'var(--pp-surface-raised)', border: '1px solid var(--pp-border)', borderRadius: 10 }}
            />
            <Bar dataKey="collected" fill="var(--pp-primary)" radius={[4, 4, 0, 0]} isAnimationActive={false} />
            <Bar dataKey="spent" fill="var(--pp-turmeric)" radius={[4, 4, 0, 0]} isAnimationActive={false} />
            <Line dataKey="profit" stroke="var(--pp-text)" strokeWidth={2} dot={{ r: 3 }} isAnimationActive={false} />
          </ComposedChart>
        </ResponsiveContainer>
      </div>
      <figcaption id={`${id}-summary`} className="pp-chart__summary">
        {t('staff.money.profitSummary', { count: data.length })}
      </figcaption>
      <table className="pp-visually-hidden">
        <caption>{t('staff.money.byMonth')}</caption>
        <thead>
          <tr>
            <th scope="col">{t('staff.money.month')}</th>
            {series.map((s) => (
              <th key={s.key} scope="col">
                {s.label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {data.map((r) => (
            <tr key={r.month}>
              <th scope="row">{formatMonth(r.month)}</th>
              <td>{formatCurrency(r.collected)}</td>
              <td>{formatCurrency(r.spent)}</td>
              <td>{formatCurrency(r.profit)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  );
};
