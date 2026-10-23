import { useState } from 'react';
import dayjs from 'dayjs';
import { DatePicker } from 'antd';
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

type Dashboard = Schemas['MoneyDashboardDto'];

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
        <DatePicker
          id="pp-money-month"
          picker="month"
          value={dayjs(`${month}-01`)}
          allowClear={false}
          inputReadOnly
          maxDate={dayjs()}
          format="MMM YYYY"
          onChange={(v) => v && setMonth(v.format('YYYY-MM'))}
        />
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
            <TrendChart
              kind="line"
              data={(d.trend ?? []).map((p) => ({ date: `${p.month}-01`, value: Number(p.total ?? 0) }))}
              colorVar="--pp-primary"
              label={t('staff.money.collected')}
              summary={t('staff.money.trendSummary', { count: d.trend?.length ?? 0 })}
              formatTick={(iso) => formatMonth(iso.slice(0, 7), true)}
              formatPoint={(iso) => formatMonth(iso.slice(0, 7))}
              formatRow={(iso) => formatMonth(iso.slice(0, 7))}
              formatValue={(v) => formatCurrency(v)}
              formatAxis={(v) => formatCompactCurrency(v)}
            />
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
          <DownloadButton url={`/owner/money/export?${params.toString()}`} fileName={`pulseport-money-${month}.xlsx`} label={t('staff.money.download')} />
        </>
      )}
    </div>
  );
};
