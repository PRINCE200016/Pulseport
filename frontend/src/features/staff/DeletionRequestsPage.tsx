import { useState } from 'react';
import { App, Button, Segmented } from 'antd';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { toApiError } from '../../api/errors';
import { StatusTag } from '../../components/StatusTag';
import { EmptyState, PageHeader, PageSkeleton } from '../../components/ui/Page';
import { QueryError, usePagedQuery } from '../../components/ui/data';
import { ConfirmDangerModal, ReasonModal } from '../../components/ui/controls';
import { AnimatePresence, m, motionTokens } from '../../components/motion/motion';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDate, formatRelative } from '../../utils/format';
import { invalidateStaff, staffKeys, useStaff, type DeletionRequest } from './api';
import { BranchScope } from './components';
import './staff.css';

const STATUS_FILTERS = ['PENDING', 'PROCESSED', 'ALL'] as const;
type StatusFilter = (typeof STATUS_FILTERS)[number];

/** PROCESSED is DONE plus REJECTED: the API filters one status at a time, so the list is filtered here. */
const apiStatus = (filter: StatusFilter) => (filter === 'PENDING' ? 'PENDING' : undefined);

/** Members' account deletion requests, newest first (Design.md 8.8, 13.2.19). */
export const DeletionRequestsPage = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const { isOwner } = useStaff();
  const client = useQueryClient();
  const { values, page, set } = useUrlState(['branchId', 'status'] as const);
  const filter: StatusFilter = (STATUS_FILTERS as readonly string[]).includes(values.status) ? (values.status as StatusFilter) : 'PENDING';
  const [approving, setApproving] = useState<DeletionRequest | null>(null);
  const [rejecting, setRejecting] = useState<DeletionRequest | null>(null);

  const query = usePagedQuery<DeletionRequest>({
    queryKey: staffKeys.deletionRequests(filter, values.branchId),
    fetchPage: (p) =>
      http.get<Page<DeletionRequest>>('/manage/delete-requests', { status: apiStatus(filter), branchId: values.branchId, page: p }),
    page,
    accumulate: true,
  });
  const items = filter === 'PROCESSED' ? query.items.filter((r) => r.status !== 'PENDING') : query.items;

  /** Drops a decided request from the cached Pending pages so its card leaves at once. */
  const removePending = (id: number) =>
    client.setQueriesData<Page<DeletionRequest>>({ queryKey: ['staff', 'delete-requests', 'PENDING'] }, (old) =>
      old ? { ...old, items: old.items.filter((i) => i.id !== id), totalItems: Math.max(0, old.totalItems - 1) } : old,
    );

  const onDecisionError = (error: unknown, id: number) => {
    const apiError = toApiError(error);
    if (apiError.code === 'OFFLINE') return;
    if (apiError.code === 'INVALID_STATUS_TRANSITION' || apiError.code === 'NOT_FOUND') {
      void message.error(apiError.code === 'NOT_FOUND' ? t('staff.deletion.gone') : apiError.message ?? t('errors.generic'), 5);
      setApproving(null);
      setRejecting(null);
      removePending(id);
      invalidateStaff(client);
    } else void message.error(apiError.message ?? t('errors.generic'), 5);
  };

  const approve = useMutation({
    mutationFn: (id: number) => http.patch(`/manage/delete-requests/${id}/approve`),
    onSuccess: (_, id) => {
      void message.success(t('staff.deletion.approved', { name: approving?.fullName }), 3);
      setApproving(null);
      removePending(id);
      invalidateStaff(client);
    },
    onError: (error, id) => onDecisionError(error, id),
  });

  const reject = useMutation({
    mutationFn: ({ id, reason }: { id: number; reason: string }) => http.patch(`/manage/delete-requests/${id}/reject`, { reason }),
    onSuccess: (_, { id }) => {
      void message.success(t('staff.deletion.rejected', { name: rejecting?.fullName }), 3);
      setRejecting(null);
      removePending(id);
      invalidateStaff(client);
    },
    onError: (error, { id }) => onDecisionError(error, id),
  });

  const hasMore = page + 1 < query.totalPages;

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.deletion.title')} subtitle={t('staff.deletion.subtitle')} />
      <BranchScope />
      <div className="pp-tabs-bar pp-scroll-x">
        <Segmented
          value={filter}
          onChange={(v) => set({ status: v === 'PENDING' ? null : String(v) })}
          options={STATUS_FILTERS.map((value) => ({ value, label: t(`staff.deletion.filter.${value}`) }))}
          aria-label={t('staff.deletion.filterLabel')}
        />
      </div>
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error && !query.items.length ? (
        <QueryError error={query.error} onRetry={query.refetch} />
      ) : !items.length && !hasMore ? (
        <EmptyState
          title={t(filter === 'PENDING' ? 'staff.deletion.emptyTitle' : 'staff.deletion.emptyAllTitle')}
          description={filter === 'PENDING' ? t('staff.deletion.emptyBody') : undefined}
        />
      ) : (
        <div className="pp-card-list">
          <ul className="pp-staff-grid" aria-label={t('staff.deletion.title')}>
            <AnimatePresence initial={false}>
              {items.map((item) => (
                <m.li key={item.id} layout="position" exit={{ opacity: 0, scale: 0.97, transition: motionTokens.fast }} className="pp-motion-move">
                  <DeletionRequestCard
                    item={item}
                    showBranch={isOwner}
                    onApprove={() => setApproving(item)}
                    onReject={() => setRejecting(item)}
                  />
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

      <ConfirmDangerModal
        open={!!approving}
        title={t('staff.deletion.approveTitle', { name: approving?.fullName })}
        consequences={[
          t('staff.deletion.consequenceData'),
          t('staff.deletion.consequenceMemberships'),
          t('staff.deletion.consequenceSignOut'),
          t('staff.deletion.consequenceFinal'),
        ]}
        confirmText={t('staff.deletion.approve')}
        loading={approve.isPending}
        onConfirm={() => approving?.id && approve.mutate(approving.id)}
        onCancel={() => setApproving(null)}
      />
      <ReasonModal
        open={!!rejecting}
        title={t('staff.deletion.rejectTitle', { name: rejecting?.fullName })}
        description={t('staff.deletion.rejectHint')}
        actionLabel={t('staff.deletion.reject')}
        minLength={2}
        loading={reject.isPending}
        onSubmit={(reason) => rejecting?.id && reject.mutate({ id: rejecting.id, reason })}
        onCancel={() => setRejecting(null)}
      />
    </div>
  );
};

/** One request (same card as approvals, Design.md 7.3); actions only while it is pending. */
const DeletionRequestCard = ({
  item,
  showBranch,
  onApprove,
  onReject,
}: {
  item: DeletionRequest;
  showBranch: boolean;
  onApprove: () => void;
  onReject: () => void;
}) => {
  const { t } = useTranslation();
  const pending = item.status === 'PENDING';
  const meta = [item.memberCode, showBranch ? item.branchName : null].filter(Boolean).join(' · ');
  return (
    <article className="pp-surface pp-staff-card" aria-label={item.fullName}>
      <div className="pp-staff-card__top">
        <h2 className="pp-staff-card__title" title={item.fullName}>
          {item.fullName}
        </h2>
        <span className="pp-staff-card__time">{t('staff.deletion.requested', { when: formatRelative(item.requestedAt) })}</span>
      </div>
      {meta && <p className="pp-staff-card__meta">{meta}</p>}
      <p className="pp-staff-card__meta pp-deletion-reason">{item.reason ? `“${item.reason}”` : t('staff.deletion.noReason')}</p>
      {!pending && (
        <p className="pp-staff-card__meta">
          <StatusTag status={item.status ?? 'DONE'} />{' '}
          {item.processedAt && t('staff.deletion.processedOn', { date: formatDate(item.processedAt) })}
          {item.status === 'REJECTED' && item.rejectionReason && ` · ${item.rejectionReason}`}
        </p>
      )}
      {pending && (
        <div className="pp-staff-card__actions">
          <Button type="text" danger onClick={onReject}>
            {t('staff.deletion.reject')}
          </Button>
          <Button type="primary" danger onClick={onApprove}>
            {t('staff.deletion.approve')}
          </Button>
        </div>
      )}
    </article>
  );
};
