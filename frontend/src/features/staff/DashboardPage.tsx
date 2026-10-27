import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { toApiError } from '../../api/errors';
import { ActionStrip, EmptyState, ListCard, PageHeader, PageSkeleton, Section, StatCard, StatGrid } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { StatusTag } from '../../components/StatusTag';
import { useAuthStore } from '../../store/authStore';
import { useUrlState } from '../../hooks/useUrlState';
import { PulsyBriefCard } from '../staffBuddy/PulsyParts';
import { formatDay, formatNumber } from '../../utils/format';
import { usePlanFeatures } from '../../components/plans/features';
import { staffKeys, useDashboard, useStaff, type EnquirySummary, type MemberRenewalDue } from './api';
import { BranchScope, RenewalRow, TrendChart } from './components';
import { FirstUseGuide } from '../../components/guide/FirstUseGuide';
import { useRenewSheets } from './RenewSameSheet';
import { AttendanceKpis } from './AttendanceInsights';
import { MemberFinder } from './MemberFinder';
import './staff.css';
import { HeroBanner } from '../../components/brand/HeroBanner';

const greetingKey = (hour: number) => (hour < 12 ? 'morning' : hour < 17 ? 'afternoon' : 'evening');

/** /owner and /branch home (Design.md 8.3, 8.4). */
export const DashboardPage = () => {
  const { t } = useTranslation();
  const { isOwner, base } = useStaff();
  const firstName = useAuthStore((s) => s.user?.fullName?.split(' ')[0] ?? '');
  const { values, set } = useUrlState(['branchId'] as const);
  const query = useDashboard(values.branchId);
  // Enquiry follow-ups due (M7.2), only when the plan includes enquiries
  const features = usePlanFeatures();
  const followUps = useQuery({
    queryKey: staffKeys.enquirySummary(isOwner ? values.branchId : ''),
    queryFn: () => http.get<EnquirySummary>('/manage/enquiries/summary', { branchId: isOwner ? values.branchId : '' }),
    enabled: !features.loading && features.has('ENQUIRIES'),
  });
  const scoped = isOwner && !!values.branchId;
  const q = (path: string) => `${base}/${path}${scoped ? `?branchId=${values.branchId}` : ''}`;

  // A stale branchId (deleted or another gym) resets the scope to All branches (8.3)
  const staleScope = scoped && toApiError(query.error).code === 'NOT_FOUND';
  useEffect(() => {
    if (staleScope) set({ branchId: null });
  }, [staleScope, set]);

  const d = query.data;
  const subtitle = d?.branchName ?? undefined;
  const header = (
    <>
      <PageHeader title={t('staff.dashboard.title')} subtitle={subtitle} />
      <BranchScope />
    </>
  );

  if (query.isLoading || staleScope) return <div className="pp-page">{header}<PageSkeleton variant="dashboard" /></div>;
  if (query.error || !d) return <div className="pp-page">{header}<QueryError error={query.error} onRetry={() => void query.refetch()} /></div>;

  const trend = d.activityTrend ?? [];
  const avg = trend.length ? Math.round(trend.reduce((s, p) => s + (p.membersLogged ?? 0), 0) / trend.length) : 0;
  const noMembers = !d.activeMembers && !d.pendingApprovals && !d.expiredThisMonth;

  return (
    <div className="pp-page">
      <FirstUseGuide role={isOwner ? 'GYM_OWNER' : 'BRANCH_ADMIN'} />
      {header}
      {/* The most common desk task first: open a member (D63) */}
      <MemberFinder branchId={isOwner ? values.branchId || undefined : undefined} />
      {/* Attendance at a glance (M7.13); hidden when the gym or branch has no attendance */}
      <AttendanceKpis branchId={isOwner ? values.branchId ?? '' : ''} />
      <HeroBanner photo="gym">
        <p className="pp-staff-greeting">{t(`staff.dashboard.greeting.${greetingKey(new Date().getHours())}`, { name: firstName })}</p>
        <p className="pp-hero-banner__sub">{formatDay(new Date())}</p>
      </HeroBanner>

      <ActionStrip
        label={t('staff.dashboard.needsAction')}
        items={[
          { label: t('staff.dashboard.pendingApprovals'), count: d.pendingApprovals, to: q('approvals') },
          { label: t('staff.dashboard.endToday'), count: d.renewalsDueToday, to: `${q('renewals')}${scoped ? '&' : '?'}days=1` },
          { label: t('staff.dashboard.endThisWeek'), count: d.renewalsDueThisWeek, to: q('renewals') },
          { label: t('staff.dashboard.expiredThisMonth'), count: d.expiredThisMonth, to: `${q('members')}${scoped ? '&' : '?'}membershipState=EXPIRED` },
          { label: t('staff.dashboard.inactiveMembers'), count: d.inactiveMembers, to: q('inactive-members') },
          ...(followUps.data
            ? [{ label: t('staff.enquiries.followUpsDue'), count: (followUps.data.dueToday ?? 0) + (followUps.data.overdue ?? 0), to: q('enquiries') }]
            : []),
        ]}
      />

      <PulsyBriefCard branchId={isOwner ? values.branchId || undefined : undefined} />

      {noMembers ? (
        <EmptyState
          title={t('staff.dashboard.emptyTitle')}
          description={isOwner ? t('staff.dashboard.emptyOwner') : t('staff.dashboard.emptyBranch')}
          action={
            <Link className="pp-button-link pp-pressable" to={isOwner ? '/owner/branches' : '/branch/qr'}>
              {isOwner ? t('staff.common.openBranches') : t('staff.common.openQr')}
            </Link>
          }
        />
      ) : (
        <>
          <StatGrid>
            <StatCard label={t('staff.dashboard.activeMembers')} value={formatNumber(d.activeMembers)} to={q('members')} />
            <StatCard label={t('staff.dashboard.newThisMonth')} value={formatNumber(d.newMembersThisMonth)} to={q('members')} />
            <StatCard label={t('staff.dashboard.loggedToday')} value={formatNumber(d.loggedToday)} />
            <StatCard
              label={t('staff.dashboard.expiredThisMonth')}
              value={formatNumber(d.expiredThisMonth)}
              tone={d.expiredThisMonth ? 'attention' : 'neutral'}
              to={`${q('members')}${scoped ? '&' : '?'}membershipState=EXPIRED`}
            />
          </StatGrid>

          <div className="pp-staff-split">
            <Section title={t('staff.dashboard.activity')} id="pp-dash-activity">
              <TrendChart
                data={trend.map((p) => ({ date: p.date, value: p.membersLogged }))}
                colorVar="--pp-primary"
                label={t('staff.dashboard.activity')}
                summary={t('staff.dashboard.avgLogged', { count: avg, value: formatNumber(avg) })}
              />
            </Section>
            {isOwner && !scoped && !!d.branches?.length && <BranchRows rows={d.branches} />}
            {!isOwner && <EndingToday />}
          </div>
        </>
      )}
    </div>
  );
};

/** Whole-gym view only: one card per branch (Design.md 8.3). */
const BranchRows = ({ rows }: { rows: NonNullable<ReturnType<typeof useDashboard>['data']>['branches'] }) => {
  const { t } = useTranslation();
  return (
    <Section title={t('staff.dashboard.branches')} id="pp-dash-branches">
      <div className="pp-staff-list">
        {rows!.map((b) => (
          <ListCard
            key={b.branchId}
            title={b.branchName}
            status={<StatusTag status={b.status ?? 'ACTIVE'} />}
            to={`/owner?branchId=${b.branchId}`}
            meta={t('staff.dashboard.branchMeta', {
              active: formatNumber(b.activeMembers),
              pending: formatNumber(b.pendingApprovals),
            })}
            keyValue={t('staff.dashboard.branchKey', {
              renewals: formatNumber(b.renewalsDueThisWeek),
              logged: formatNumber(b.loggedToday),
            })}
          />
        ))}
      </div>
    </Section>
  );
};

/** Branch home: memberships ending today, top 5 (Design.md 8.4). */
const EndingToday = () => {
  const { t } = useTranslation();
  const renewal = useRenewSheets();
  const query = useQuery({
    queryKey: ['staff', 'renewals', 'today-top'],
    queryFn: () => http.get<Page<MemberRenewalDue>>('/manage/renewals-due', { days: 1, size: 5 }),
  });
  const rows = (query.data?.items ?? []).filter((r) => r.daysLeft === 0);
  return (
    <Section title={t('staff.dashboard.endingToday')} id="pp-dash-ending">
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : rows.length ? (
        <div className="pp-staff-list">
          {rows.map((r) => (
            <RenewalRow key={r.membershipId ?? r.memberId} row={r} onRenew={renewal.renew} onRenewSame={renewal.renewSame} showBranch={false} />
          ))}
        </div>
      ) : (
        <p className="pp-muted">{t('staff.renewals.empty.1')}</p>
      )}
      {renewal.sheet}
    </Section>
  );
};
