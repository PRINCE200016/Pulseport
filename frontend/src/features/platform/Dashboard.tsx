import { Link } from 'react-router-dom';
import { Skeleton } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { ActionStrip, EmptyState, ListCard, PageHeader, PageSkeleton, Section, StatCard, StatGrid } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { useAuthStore } from '../../store/authStore';
import { formatCompactCurrency, formatCurrency, formatDay, formatMonth, formatNumber, formatRelative } from '../../utils/format';
import { TrendChart } from '../staff/components';
import { api, keys, type GymStatus } from './api';
import { RenewalCard } from './Renewals';
import { PulsyBriefCard } from '../staffBuddy/PulsyParts';
import './platform.css';
import { HeroBanner } from '../../components/brand/HeroBanner';

const STATUS_ORDER: GymStatus[] = ['ACTIVE', 'GRACE', 'ON_HOLD', 'BLOCKED', 'PENDING', 'REJECTED', 'DELETION_SCHEDULED'];

const DashboardPage = () => {
  const { t } = useTranslation();
  const name = useAuthStore((s) => s.user?.fullName?.split(' ')[0]);
  const dashboard = useQuery({ queryKey: keys.dashboard, queryFn: api.dashboard });
  const renewals = useQuery({ queryKey: [...keys.renewals, 'top5'], queryFn: () => api.renewals(15, 0, 5) });

  const header = (
    <HeroBanner photo="platform">
      <PageHeader title={t('platform.dashboard.title')} subtitle={`${t('platform.dashboard.greeting', { name })} ${formatDay(new Date())}`} />
    </HeroBanner>
  );

  if (dashboard.isLoading)
    return (
      <div className="pp-page">
        {header}
        <PageSkeleton variant="dashboard" />
      </div>
    );
  if (dashboard.error || !dashboard.data)
    return (
      <div className="pp-page">
        {header}
        <QueryError error={dashboard.error} onRetry={() => void dashboard.refetch()} />
      </div>
    );

  const d = dashboard.data;
  const byStatus = d.gymsByStatus ?? {};
  const maxCount = Math.max(1, ...STATUS_ORDER.map((s) => byStatus[s] ?? 0));
  const months = d.revenueByMonth ?? [];
  const bestMonth = months.reduce<(typeof months)[number] | undefined>((best, m) => (Number(m.amount ?? 0) > Number(best?.amount ?? 0) ? m : best), undefined);
  const ai = { today: d.aiUsage?.today ?? 0, globalDailyCap: d.aiUsage?.globalDailyCap ?? 0, last30Days: d.aiUsage?.last30Days ?? 0, membersLast30Days: d.aiUsage?.membersLast30Days ?? 0 };
  const capReached = ai.globalDailyCap > 0 && ai.today >= ai.globalDailyCap;

  return (
    <div className="pp-page">
      {header}
      <ActionStrip
        label={t('platform.dashboard.needsAction')}
        items={[
          { label: t('platform.dashboard.requests'), count: d.pendingRequests, to: '/platform/gym-requests' },
          { label: t('platform.dashboard.renewals15'), count: d.renewalsDueIn15Days, to: '/platform/renewals?days=15' },
          { label: t('platform.dashboard.inGrace'), count: byStatus.GRACE, to: '/platform/gyms?status=GRACE' },
          { label: t('platform.dashboard.blocked'), count: byStatus.BLOCKED, to: '/platform/gyms?status=BLOCKED' },
        ]}
      />
      <PulsyBriefCard />
      <StatGrid>
        <StatCard label={t('platform.dashboard.totalGyms')} value={formatNumber(d.totalGyms)} to="/platform/gyms" />
        <StatCard label={t('platform.dashboard.activeGyms')} value={formatNumber(byStatus.ACTIVE)} to="/platform/gyms?status=ACTIVE" />
        <StatCard label={t('platform.dashboard.revenueMonth')} value={formatCurrency(d.revenue?.thisMonth ?? 0)} />
        <StatCard label={t('platform.dashboard.revenueYear')} value={formatCurrency(d.revenue?.thisYear ?? 0)} />
        <StatCard label={t('platform.dashboard.activeMembers')} value={formatNumber(d.activeMembers ?? 0)} />
      </StatGrid>

      <div className="pp-dash-grid">
        <Section title={t('platform.dashboard.revenueByMonth')} id="pp-dash-revenue">
          <TrendChart
            data={months.map((m) => ({ date: `${m.month}-01`, value: Number(m.amount ?? 0) }))}
            colorVar="--pp-primary"
            label={t('platform.dashboard.revenueByMonth')}
            formatTick={(iso) => formatMonth(iso, true)}
            formatPoint={(iso) => formatMonth(iso)}
            formatRow={(iso) => formatMonth(iso)}
            formatValue={(v) => formatCurrency(v)}
            formatAxis={formatCompactCurrency}
            summary={t('platform.dashboard.revenueSummary', {
              total: formatCurrency(months.reduce((sum, m) => sum + Number(m.amount ?? 0), 0)),
              best: bestMonth ? formatMonth(bestMonth.month) : '-',
              amount: formatCurrency(bestMonth?.amount ?? 0),
            })}
          />
        </Section>

        <Section
          title={t('platform.dashboard.aiTitle')}
          id="pp-dash-ai"
          action={<Link to="/platform/ai-usage">{t('platform.common.seeAll')}</Link>}
        >
          <p className={`pp-flush${capReached ? ' pp-field__error' : ''}`}>
            {t('platform.dashboard.aiToday', { used: formatNumber(ai.today), cap: formatNumber(ai.globalDailyCap) })}
            {capReached && ` ${t('platform.dashboard.aiCapReached')}`}
          </p>
          <span className="pp-bars__track" aria-hidden="true">
            <span className="pp-bars__fill" style={{ width: `${Math.min(100, (ai.today / Math.max(1, ai.globalDailyCap)) * 100)}%` }} />
          </span>
          <p className="pp-muted pp-flush">
            {t('platform.dashboard.ai30', { count: ai.last30Days, requests: formatNumber(ai.last30Days), members: formatNumber(ai.membersLast30Days) })}
          </p>
        </Section>
        <Section title={t('platform.dashboard.byStatus')} id="pp-dash-status">
          <ul className="pp-bars">
            {STATUS_ORDER.map((status) => {
              const count = byStatus[status] ?? 0;
              return (
                <li key={status}>
                  <Link to={`/platform/gyms?status=${status}`} className="pp-bars__row pp-pressable">
                    <span className="pp-bars__label">{t(`statusNames.${status}`)}</span>
                    <span className="pp-bars__count pp-tabular">{formatNumber(count)}</span>
                    <span className="pp-bars__track" aria-hidden="true">
                      <span className="pp-bars__fill" style={{ width: `${(count / maxCount) * 100}%` }} />
                    </span>
                  </Link>
                </li>
              );
            })}
          </ul>
        </Section>

        <Section
          title={t('platform.dashboard.renewalsDue')}
          id="pp-dash-renewals"
          action={<Link to="/platform/renewals">{t('platform.common.seeAll')}</Link>}
        >
          {renewals.isLoading ? (
            <Skeleton active paragraph={{ rows: 3 }} />
          ) : renewals.error ? (
            <QueryError error={renewals.error} onRetry={() => void renewals.refetch()} />
          ) : renewals.data?.items.length ? (
            <div className="pp-card-list__items">
              {renewals.data.items.map((row) => (
                <RenewalCard key={row.gymId} row={row} />
              ))}
            </div>
          ) : (
            <p className="pp-muted">{t('platform.dashboard.noRenewals')}</p>
          )}
        </Section>

        <Section title={t('platform.dashboard.inactiveGyms', { count: d.inactiveGyms ?? 0 })} id="pp-dash-inactive">
          <p className="pp-muted pp-flush">{t('platform.dashboard.inactiveHint')}</p>
          {d.inactiveGymList?.length ? (
            <div className="pp-card-list__items">
              {d.inactiveGymList.map((gym) => (
                <ListCard
                  key={gym.id}
                  to={`/platform/gyms/${gym.id}`}
                  title={<span title={gym.name}>{gym.name}</span>}
                  meta={gym.gymCode}
                  keyValue={t('platform.dashboard.lastLogin', {
                    when: gym.lastLoginAt ? formatRelative(gym.lastLoginAt) : t('platform.dashboard.never'),
                  })}
                />
              ))}
            </div>
          ) : (
            <EmptyState title={t('platform.dashboard.noInactive')} />
          )}
        </Section>
      </div>
    </div>
  );
};

export default DashboardPage;
