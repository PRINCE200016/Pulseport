import { useState } from 'react';
import { Button, Segmented } from 'antd';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { EmptyState, PageHeader, PageSkeleton } from '../../components/ui/Page';
import { QueryError, usePagedQuery } from '../../components/ui/data';
import { Stagger } from '../../components/motion/motion';
import { useUrlState } from '../../hooks/useUrlState';
import { staffKeys, useStaff, type MemberRenewalDue } from './api';
import { BranchScope, RenewalRow } from './components';
import { RenewSheet } from './RenewSheet';
import './staff.css';

const DAYS = ['1', '3', '7'] as const;

/** Memberships ending soon (Design.md 8.4). Renewed members drop off the list. */
export const RenewalsPage = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const { values, page, set } = useUrlState(['days', 'branchId'] as const);
  const days = (DAYS as readonly string[]).includes(values.days) ? values.days : '7';
  const [renewing, setRenewing] = useState<MemberRenewalDue | null>(null);

  const query = usePagedQuery({
    queryKey: staffKeys.renewals(days, values.branchId),
    fetchPage: (p) => http.get<Page<MemberRenewalDue>>('/manage/renewals-due', { days, branchId: values.branchId, page: p }),
    page,
    accumulate: true,
  });
  // Today = days=1 rows that end today. shortcut: filtered on the client, so "Load more" counts include tomorrow's rows
  const rows = days === '1' ? query.items.filter((r) => r.daysLeft === 0) : query.items;

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.renewals.title')} />
      <BranchScope />
      <div className="pp-staff-segmented">
        <Segmented
          value={days}
          onChange={(v) => set({ days: v === '7' ? null : String(v) })}
          options={DAYS.map((d) => ({ value: d, label: t(`staff.renewals.range.${d}`) }))}
          aria-label={t('staff.renewals.rangeLabel')}
        />
      </div>
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error && !rows.length ? (
        <QueryError error={query.error} onRetry={query.refetch} />
      ) : !rows.length ? (
        <EmptyState title={t(`staff.renewals.empty.${days}`)} />
      ) : (
        <div className="pp-card-list">
          <Stagger className="pp-staff-grid">
            {rows.map((r) => (
              <RenewalRow key={r.membershipId ?? r.memberId} row={r} onRenew={setRenewing} showBranch={isOwner} />
            ))}
          </Stagger>
          {page + 1 < query.totalPages && (
            <Button block size="large" loading={query.isFetchingMore} onClick={() => set({ page: page + 1 })}>
              {t('list.loadMore')}
            </Button>
          )}
        </div>
      )}
      {renewing && <RenewSheet memberId={String(renewing.memberId)} onClose={() => setRenewing(null)} />}
    </div>
  );
};
