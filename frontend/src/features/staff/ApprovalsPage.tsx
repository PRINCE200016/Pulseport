import { Suspense, useState } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { App, Button } from 'antd';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { toApiError } from '../../api/errors';
import { EmptyState, PageHeader, PageSkeleton } from '../../components/ui/Page';
import { QueryError, usePagedQuery } from '../../components/ui/data';
import { DownloadButton, ReasonModal } from '../../components/ui/controls';
import { AnimatePresence, m, motionTokens } from '../../components/motion/motion';
import { useUrlState } from '../../hooks/useUrlState';
import { useAuthStore } from '../../store/authStore';
import { formatRelative, toDate } from '../../utils/format';
import { invalidateStaff, staffKeys, useStaff, type PendingMember } from './api';
import { PhoneMatchList, type PhoneMatch } from './PhoneInUse';
import { BranchScope, PhoneLink } from './components';
import './staff.css';

export interface ApprovalsOutlet {
  items: PendingMember[];
  isLoading: boolean;
  /** Drops a decided registration from every cached page so its card leaves at once. */
  remove: (id: number) => void;
}

const ageFrom = (dob?: string) => {
  if (!dob) return null;
  const birth = toDate(dob);
  const now = new Date();
  const age = now.getFullYear() - birth.getFullYear() - (now < new Date(now.getFullYear(), birth.getMonth(), birth.getDate()) ? 1 : 0);
  return age >= 0 ? age : null;
};

/** Pending approvals, oldest first (Design.md 8.4). */
export const ApprovalsPage = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const { isOwner } = useStaff();
  const { search } = useLocation();
  const client = useQueryClient();
  const branchUserId = useAuthStore((s) => s.user?.branchId);
  const { values, page, set } = useUrlState(['branchId'] as const);
  const [rejecting, setRejecting] = useState<PendingMember | null>(null);

  const query = usePagedQuery({
    queryKey: staffKeys.approvals(values.branchId),
    fetchPage: (p) => http.get<Page<PendingMember>>('/manage/approvals', { branchId: values.branchId, page: p }),
    page,
    accumulate: true,
  });

  const remove = (id: number) =>
    client.setQueriesData<Page<PendingMember>>({ queryKey: ['staff', 'approvals'] }, (old) =>
      old ? { ...old, items: old.items.filter((i) => i.id !== id), totalItems: Math.max(0, old.totalItems - 1) } : old,
    );

  const reject = useMutation({
    mutationFn: ({ id, reason }: { id: number; reason: string }) => http.patch(`/manage/approvals/${id}/reject`, { reason }),
    onSuccess: (_, { id }) => {
      void message.success(t('staff.approvals.rejected', { name: rejecting?.fullName }), 2.5);
      setRejecting(null);
      remove(id);
      invalidateStaff(client);
    },
    onError: (error, { id }) => {
      const apiError = toApiError(error);
      if (apiError.code === 'INVALID_STATUS_TRANSITION' || apiError.code === 'NOT_FOUND') {
        void message.error(apiError.code === 'NOT_FOUND' ? t('staff.approvals.gone') : apiError.message ?? t('errors.generic'), 5);
        setRejecting(null);
        remove(id);
        invalidateStaff(client);
      } else void message.error(apiError.message ?? t('errors.generic'), 5);
    },
  });

  const emptyAction = isOwner ? (
    <Link className="pp-button-link pp-pressable" to="/owner/branches">
      {t('staff.common.openBranches')}
    </Link>
  ) : branchUserId ? (
    <DownloadButton url={`/manage/branches/${branchUserId}/qr-poster`} fileName={`syno-branch-${branchUserId}-poster.pdf`} label={t('staff.qr.downloadPoster')} />
  ) : null;

  const hasMore = page + 1 < query.totalPages;

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.approvals.title')} />
      <BranchScope />
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error && !query.items.length ? (
        <QueryError error={query.error} onRetry={query.refetch} />
      ) : !query.items.length ? (
        <EmptyState title={t('staff.approvals.emptyTitle')} description={t('staff.approvals.emptyBody')} action={emptyAction} />
      ) : (
        <div className="pp-card-list">
          <ul className="pp-staff-grid" aria-label={t('staff.approvals.title')}>
            <AnimatePresence initial={false}>
              {query.items.map((item) => (
                <m.li
                  key={item.id}
                  layout="position"
                  exit={{ opacity: 0, scale: 0.97, transition: motionTokens.fast }}
                  className="pp-motion-move"
                >
                  <ApprovalCard item={item} showBranch={isOwner} search={search} onReject={() => setRejecting(item)} />
                </m.li>
              ))}
            </AnimatePresence>
          </ul>
          {hasMore && (
            <Button block size="large" loading={query.isFetchingMore} onClick={() => set({ page: page + 1 })}>
              {t('list.loadMore')}
            </Button>
          )}
        </div>
      )}

      <ReasonModal
        open={!!rejecting}
        title={t('staff.approvals.rejectTitle', { name: rejecting?.fullName })}
        description={t('staff.approvals.rejectHint')}
        actionLabel={t('staff.approvals.reject')}
        minLength={2}
        loading={reject.isPending}
        onSubmit={(reason) => rejecting?.id && reject.mutate({ id: rejecting.id, reason })}
        onCancel={() => setRejecting(null)}
      />

      <Suspense fallback={null}>
        <Outlet context={{ items: query.items, isLoading: query.isLoading, remove } satisfies ApprovalsOutlet} />
      </Suspense>
    </div>
  );
};

/** Pending registration (Design.md 7.3 ApprovalCard). */
const ApprovalCard = ({ item, showBranch, search, onReject }: { item: PendingMember; showBranch: boolean; search: string; onReject: () => void }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const age = ageFrom(item.dateOfBirth);
  const facts = [item.gender ? t(`staff.gender.${item.gender}`) : null, age != null ? t('staff.approvals.age', { count: age }) : null]
    .filter(Boolean)
    .join(' · ');
  // phoneMatch (D68) is newer than docs/openapi.json
  const phoneMatch = (item as PendingMember & { phoneMatch?: PhoneMatch | null }).phoneMatch ?? null;
  return (
    <article className="pp-surface pp-staff-card" aria-label={item.fullName}>
      <div className="pp-staff-card__top">
        <h2 className="pp-staff-card__title" title={item.fullName}>
          {item.fullName}
        </h2>
        <span className="pp-staff-card__time">{t('staff.approvals.registered', { when: formatRelative(item.registeredAt) })}</span>
      </div>
      <p className="pp-staff-card__meta">
        <PhoneLink phone={item.phone} />
      </p>
      {/* D68: a phone other members use is a warning only; self-registration is never blocked */}
      {phoneMatch && (
        <div className="pp-phone-in-use pp-phone-in-use--compact" role="note">
          <PhoneMatchList match={phoneMatch} prefix="alsoUsedBy" />
        </div>
      )}
      <p className="pp-staff-card__meta pp-staff-truncate" title={item.email}>
        {item.email}
      </p>
      {(facts || showBranch) && <p className="pp-staff-card__meta">{[facts, showBranch ? item.branchName : null].filter(Boolean).join(' · ')}</p>}
      <div className="pp-staff-card__actions">
        <Button type="text" danger onClick={onReject}>
          {t('staff.approvals.reject')}
        </Button>
        <Button type="primary" onClick={() => navigate(`${item.id}/approve${search}`)}>
          {t('staff.approvals.approve')}
        </Button>
      </div>
    </article>
  );
};
