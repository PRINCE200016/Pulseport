import { useEffect, useState } from 'react';
import { Link, Outlet, useNavigate, useParams } from 'react-router-dom';
import { Button, Skeleton } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { http, type Schemas } from '../../api/http';
import { toast } from '../../app/navigation';
import { StatusTag } from '../../components/StatusTag';
import { EmptyState, ListCard, PageHeader, PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { ReasonModal, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, DateField, NumberField, SelectField, TextAreaField } from '../../components/form/form';
import { Stagger } from '../../components/motion/motion';
import { formatDate, formatRelative, isoToday } from '../../utils/format';
import { api, handleActionError, invalidatePlatform, keys, type GymListItem } from './api';
import { Kv, NotFoundBlock, TelLink, usePlanText } from './shared';
import { toApiError } from '../../api/errors';
import './platform.css';

/** Gym requests list; from lg a master-detail with the selected request beside it (Design.md 8.2). */
const GymRequestsPage = () => {
  const { t } = useTranslation();
  const compact = useIsCompact();
  const { gymId } = useParams();
  const [page, setPage] = useState(0);
  const query = usePagedQuery<GymListItem>({
    queryKey: [...keys.gyms, 'pending'],
    fetchPage: (p) => api.gyms({ status: 'PENDING', sort: 'createdAt,asc', page: p }),
    page,
    accumulate: true,
  });

  if (compact && gymId) return <Outlet />;

  const hasMore = page + 1 < query.totalPages;
  const list = query.isLoading ? (
    <PageSkeleton variant="list" />
  ) : query.error && !query.items.length ? (
    <QueryError error={query.error} onRetry={query.refetch} />
  ) : !query.items.length ? (
    <EmptyState
      title={t('platform.requests.empty')}
      description={t('platform.requests.emptyHint')}
      action={
        <Link to="/platform/settings" className="pp-button-link pp-pressable">
          {t('platform.requests.openQr')}
        </Link>
      }
    />
  ) : (
    <div className="pp-card-list">
      <Stagger className="pp-card-list__items">
        {query.items.map((gym) => (
          <div key={gym.id} className={String(gym.id) === gymId ? 'pp-selected' : undefined}>
            <ListCard
              to={`/platform/gym-requests/${gym.id}`}
              title={<span title={gym.name}>{gym.name}</span>}
              meta={[gym.city, gym.ownerName].filter(Boolean).join(' · ')}
              keyValue={t('platform.requests.submitted', { when: formatRelative(gym.createdAt) })}
            />
          </div>
        ))}
      </Stagger>
      {hasMore && (
        <Button block size="large" loading={query.isFetchingMore} onClick={() => setPage(page + 1)}>
          {t('list.loadMore')}
        </Button>
      )}
    </div>
  );

  return (
    <div className="pp-page">
      <PageHeader title={t('platform.requests.title')} />
      {compact ? (
        list
      ) : (
        <div className="pp-master-detail">
          <div className="pp-master-detail__list">{list}</div>
          <div className="pp-master-detail__detail">
            {gymId ? <Outlet /> : query.items.length > 0 && <p className="pp-muted">{t('platform.requests.select')}</p>}
          </div>
        </div>
      )}
    </div>
  );
};

const approveSchema = (t: TFunction) => {
  const required = { required_error: t('form.required'), invalid_type_error: t('form.required') };
  return z.object({
    planId: z.number(required),
    startDate: z.string(required).min(1, t('form.required')),
    amountPaid: z.number().min(0, t('platform.renew.amountRule')).max(99999999.99, t('platform.renew.amountRule')).nullable().optional(),
    paymentNote: z.string().max(500).optional(),
  });
};
type ApproveValues = z.infer<ReturnType<typeof approveSchema>>;

const ApproveSheet = ({ gym, onClose }: { gym: Schemas['GymDetailDto']; onClose: () => void }) => {
  const { t } = useTranslation();
  const client = useQueryClient();
  const navigate = useNavigate();
  const planText = usePlanText();
  const plans = useQuery({ queryKey: [...keys.plans, 'active'], queryFn: () => api.plans(true) });
  const form = useForm<ApproveValues>({ resolver: zodResolver(approveSchema(t)), defaultValues: { startDate: isoToday(), paymentNote: '' } });

  const approve = useMutation({
    mutationFn: (values: ApproveValues) =>
      http.patch<Schemas['GymDecisionResponse']>(`/platform/gyms/${gym.id}/approve`, {
        ...values,
        amountPaid: values.amountPaid ?? undefined,
        paymentNote: values.paymentNote?.trim() || undefined,
      }),
    onSuccess: (data) => {
      toast.success(t('platform.requests.approved', { name: data.name, code: data.gymCode }));
      invalidatePlatform(client);
    },
    onError: (error) => {
      const apiError = toApiError(error);
      if (apiError.fieldErrors.length) applyServerErrors(error, form.setError);
      else {
        handleActionError(error, client, t('platform.requests.gone'));
        if (apiError.code === 'INVALID_STATUS_TRANSITION' || apiError.code === 'NOT_FOUND') onClose();
      }
    },
  });

  // Leave after the render that clears `dirty`, so the unsaved-changes guard lets it through
  useEffect(() => {
    if (approve.isSuccess) navigate('/platform/gym-requests');
  }, [approve.isSuccess, navigate]);

  return (
    <ResponsiveSheet
      title={t('platform.requests.approveTitle', { name: gym.name })}
      onClose={onClose}
      dirty={form.formState.isDirty && !approve.isSuccess}
      footer={
        <Button type="primary" size="large" loading={approve.isPending} onClick={form.handleSubmit((v) => approve.mutate(v))}>
          {t('platform.requests.approve')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={form.handleSubmit((v) => approve.mutate(v))} noValidate>
        <SelectField
          control={form.control}
          name="planId"
          label={t('platform.renew.plan')}
          loading={plans.isLoading}
          options={(plans.data?.items ?? []).map(planText.option)}
          placeholder={t('platform.renew.choosePlan')}
        />
        <DateField control={form.control} name="startDate" label={t('platform.requests.startDate')} />
        <NumberField control={form.control} name="amountPaid" label={t('platform.renew.amount')} required={false} min={0} step={1} decimal prefix="₹" />
        <TextAreaField control={form.control} name="paymentNote" label={t('platform.renew.note')} hint={t('platform.renew.noteHint')} required={false} maxLength={500} />
        <button type="submit" hidden />
      </form>
    </ResponsiveSheet>
  );
};

/** One pending registration: gym, owner, first branch; Approve gym / Reject (Design.md 8.2). */
export const GymRequestDetail = () => {
  const { t } = useTranslation();
  const compact = useIsCompact();
  const { gymId = '' } = useParams();
  const client = useQueryClient();
  const navigate = useNavigate();
  const [sheet, setSheet] = useState<'approve' | 'reject' | null>(null);
  const gym = useQuery({ queryKey: keys.gym(gymId), queryFn: () => api.gym(gymId) });

  const reject = useMutation({
    mutationFn: (reason: string) => http.patch(`/platform/gyms/${gymId}/reject`, { reason }),
    onSuccess: () => {
      toast.success(t('platform.requests.rejected'));
      invalidatePlatform(client);
      setSheet(null);
      navigate('/platform/gym-requests');
    },
    onError: (error) => {
      handleActionError(error, client, t('platform.requests.gone'));
      setSheet(null);
    },
  });

  const back = '/platform/gym-requests';
  const header = (title: string) => (compact ? <PageHeader title={title} back={back} /> : <h2 className="pp-detail-title">{title}</h2>);

  if (gym.isLoading) return compact ? <PageSkeleton variant="detail" /> : <Skeleton active paragraph={{ rows: 8 }} />;
  if (gym.error || !gym.data) {
    return (
      <div className="pp-page">
        {header(t('platform.requests.title'))}
        {toApiError(gym.error).code === 'NOT_FOUND' ? (
          <NotFoundBlock message={t('platform.requests.gone')} to={back} label={t('platform.requests.backToList')} />
        ) : (
          <QueryError error={gym.error} onRetry={() => void gym.refetch()} />
        )}
      </div>
    );
  }

  const g = gym.data;
  const branch = g.branches?.[0];
  const pending = g.status === 'PENDING';
  return (
    <div className="pp-page">
      {header(g.name ?? '')}
      <div className="pp-detail-meta">
        <StatusTag status={g.status ?? 'PENDING'} />
        <span className="pp-muted">{t('platform.requests.submittedOn', { date: formatDate(g.createdAt) })}</span>
      </div>
      {!pending && (
        <p className="pp-muted">
          {t('platform.requests.decided')} <Link to={`/platform/gyms/${g.id}`}>{t('platform.requests.openGym')}</Link>
        </p>
      )}
      <Section title={t('platform.gym.gymSection')}>
        <Kv
          items={[
            [t('platform.gym.address'), [g.address, g.city, g.state].filter(Boolean).join(', ')],
            [t('platform.gym.timezone'), g.timezone],
          ]}
        />
      </Section>
      <Section title={t('platform.gym.owner')}>
        <Kv
          items={[
            [t('platform.gym.ownerName'), g.owner?.fullName ?? g.ownerName],
            [t('platform.gym.email'), <a href={`mailto:${g.owner?.email ?? g.email}`}>{g.owner?.email ?? g.email}</a>],
            [t('platform.gym.phone'), <TelLink phone={g.owner?.phone ?? g.phone} />],
          ]}
        />
      </Section>
      {branch && (
        <Section title={t('platform.requests.firstBranch')}>
          <Kv
            items={[
              [t('platform.gym.branchName'), branch.name],
              [t('platform.gyms.col.city'), branch.city],
              [t('platform.gym.phone'), <TelLink phone={branch.phone} />],
            ]}
          />
        </Section>
      )}
      {pending && (
        <StickyActionBar>
          <Button type="primary" size="large" onClick={() => setSheet('approve')}>
            {t('platform.requests.approve')}
          </Button>
          <Button size="large" danger type="text" onClick={() => setSheet('reject')}>
            {t('platform.requests.reject')}
          </Button>
        </StickyActionBar>
      )}
      {sheet === 'approve' && <ApproveSheet gym={g} onClose={() => setSheet(null)} />}
      <ReasonModal
        open={sheet === 'reject'}
        title={t('platform.requests.rejectTitle', { name: g.name })}
        description={t('platform.requests.rejectHint')}
        actionLabel={t('platform.requests.rejectAction')}
        loading={reject.isPending}
        onSubmit={(reason) => reject.mutate(reason)}
        onCancel={() => setSheet(null)}
      />
    </div>
  );
};

export default GymRequestsPage;
