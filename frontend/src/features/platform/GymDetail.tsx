import { useEffect, useState } from 'react';
import { Link, Outlet, useNavigate, useParams } from 'react-router-dom';
import { Button, Input, Modal, Segmented, Typography } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import { Sheet } from '../../components/Sheet';
import { StatusBanner } from '../../components/StatusBanner';
import { StatusTag } from '../../components/StatusTag';
import { ListCard, PageHeader, PageSkeleton, Section } from '../../components/ui/Page';
import { DataTable, QueryError, useIsCompact, useIsPhone, usePagedQuery } from '../../components/ui/data';
import { ReasonModal, StickyActionBar } from '../../components/ui/controls';
import { useUrlState } from '../../hooks/useUrlState';
import { formatCurrency, formatDate } from '../../utils/format';
import { api, DANGER_ACTIONS, handleActionError, invalidatePlatform, keys, RENEWABLE, type GymDetail, type GymStatus, type GymSubscription } from './api';
import { GymLifecycleTimeline, Kv, NotFoundBlock, PlanLimitMeter, TelLink } from './shared';
import { DeletionBanner, DeletionZone } from './DeletionZone';
import { BranchJoinQr } from './BranchJoinQr';
import { QrcodeOutlined } from '@ant-design/icons';
import './platform.css';

const TABS = ['overview', 'branches', 'subscriptions'] as const;

const SubscriptionBlock = ({ title, sub }: { title: string; sub: GymSubscription }) => {
  const { t } = useTranslation();
  return (
    <div className="pp-surface">
      <h4 className="pp-surface__title">{title}</h4>
      <Kv
        items={[
          [t('platform.gyms.col.plan'), sub.planName],
          [t('platform.gym.period'), `${formatDate(sub.startDate)} - ${formatDate(sub.endDate)}`],
          [t('platform.gym.graceEnd'), formatDate(sub.graceEndDate)],
          [t('platform.gym.amount'), formatCurrency(sub.amountPaid)],
        ]}
      />
    </div>
  );
};

const Overview = ({ gym }: { gym: GymDetail }) => {
  const { t } = useTranslation();
  const usage = gym.usage;
  return (
    <>
      {gym.status === 'REJECTED' && gym.rejectionReason && (
        <Section title={t('platform.gym.rejectionReason')}>
          <p className="pp-flush">{gym.rejectionReason}</p>
        </Section>
      )}
      <Section title={t('platform.gym.gymSection')}>
        <Kv
          items={[
            [t('platform.gym.address'), [gym.address, gym.city, gym.state].filter(Boolean).join(', ')],
            [t('platform.gym.timezone'), gym.timezone],
            [t('platform.gym.email'), gym.email && <a href={`mailto:${gym.email}`}>{gym.email}</a>],
            [t('platform.gym.phone'), <TelLink phone={gym.phone} />],
            [
              t('platform.gym.referredBy'),
              gym.referredBy ? (
                <Link to={`/platform/gyms/${gym.referredBy.id}`}>{`${gym.referredBy.name} (${gym.referredBy.gymCode})`}</Link>
              ) : (
                '-'
              ),
            ],
            [t('platform.gym.referrals'), t('platform.gym.referralsCount', { count: gym.referralsMade ?? 0 })],
          ]}
        />
      </Section>
      <Section title={t('platform.gym.subscription')}>
        {gym.currentSubscription ? (
          <SubscriptionBlock title={t('platform.gym.current')} sub={gym.currentSubscription} />
        ) : (
          <p className="pp-muted pp-flush">{t('platform.gym.noSubscription')}</p>
        )}
        {gym.upcomingSubscription && <SubscriptionBlock title={t('platform.gym.upcoming')} sub={gym.upcomingSubscription} />}
      </Section>
      {usage && (
        <Section title={t('platform.gym.usage')}>
          {usage.maxBranches == null && usage.maxMembers == null && !gym.currentSubscription && <p className="pp-muted pp-flush">{t('platform.gyms.noPlan')}</p>}
          <PlanLimitMeter label={t('platform.gym.branches')} used={usage.activeBranches ?? 0} max={usage.maxBranches} />
          <PlanLimitMeter label={t('platform.gym.members')} used={usage.activeMembers ?? 0} max={usage.maxMembers} />
        </Section>
      )}
    </>
  );
};

// The branch details for the platform admin (D96) are newer than the generated API types
type BranchAdminRow = { id?: number; fullName?: string; staffCode?: string | null; email?: string | null; phone?: string | null; status?: string };
type BranchRow = NonNullable<GymDetail['branches']>[number] & {
  address?: string | null;
  geofenceEnabled?: boolean;
  activeMembers?: number;
  pendingMembers?: number;
  totalMembers?: number;
  joinUrl?: string | null;
  admins?: BranchAdminRow[];
};

/** Each branch with address, phone, counts, its branch admins and the member join QR (D96). No member names. */
const Branches = ({ gym }: { gym: GymDetail }) => {
  const { t } = useTranslation();
  const [qrFor, setQrFor] = useState<BranchRow | null>(null);
  const branches = (gym.branches ?? []) as BranchRow[];
  if (!branches.length) return <p className="pp-muted">{t('platform.gym.noBranches')}</p>;
  return (
    <>
      <div className="pp-card-list__items pp-grid-md-2">
        {branches.map((b) => (
          <section key={b.id} className="pp-surface pp-pbranch" aria-labelledby={`pp-pbranch-${b.id}`}>
            <div className="pp-pbranch__top">
              <div>
                <h3 id={`pp-pbranch-${b.id}`} className="pp-pbranch__name">
                  {b.name}
                </h3>
                <p className="pp-pbranch__meta">{[b.branchCode, b.city].filter(Boolean).join(' · ')}</p>
              </div>
              <StatusTag status={b.status ?? 'ACTIVE'} />
            </div>
            {(b.address || b.phone) && (
              <p className="pp-pbranch__meta">
                {b.address}
                {b.address && b.phone ? ' · ' : ''}
                {b.phone && <TelLink phone={b.phone} />}
              </p>
            )}
            <div className="pp-pbranch__stats">
              <span>
                <b>{b.activeMembers ?? 0}</b>
                {t('platform.branch.active')}
              </span>
              <span>
                <b>{b.pendingMembers ?? 0}</b>
                {t('platform.branch.pending')}
              </span>
              <span>
                <b>{b.totalMembers ?? 0}</b>
                {t('platform.branch.total')}
              </span>
            </div>
            <p className="pp-pbranch__tags">
              <span className="pp-pbranch__tag">{t(b.attendanceEnabled ? 'platform.branch.attendanceOn' : 'platform.branch.attendanceOff')}</span>
              <span className="pp-pbranch__tag">{t(b.geofenceEnabled ? 'platform.branch.geofenceOn' : 'platform.branch.geofenceOff')}</span>
            </p>
            <div>
              <h4 className="pp-pbranch__sub">{t('platform.branch.admins')}</h4>
              {!b.admins?.length ? (
                <p className="pp-muted pp-flush">{t('platform.branch.noAdmins')}</p>
              ) : (
                <ul className="pp-pbranch__admins">
                  {b.admins.map((a) => (
                    <li key={a.id}>
                      <span>
                        <b>{a.fullName}</b>
                        <small>{[a.staffCode, a.email].filter(Boolean).join(' · ')}</small>
                      </span>
                      {a.phone && <TelLink phone={a.phone} />}
                      <StatusTag status={a.status ?? 'ACTIVE'} />
                    </li>
                  ))}
                </ul>
              )}
            </div>
            <Button icon={<QrcodeOutlined />} onClick={() => setQrFor(b)} disabled={!b.joinUrl}>
              {t('platform.branch.showQr')}
            </Button>
          </section>
        ))}
      </div>
      {qrFor && <BranchJoinQr gymId={String(gym.id)} branch={qrFor} open onClose={() => setQrFor(null)} />}
    </>
  );
};

const Subscriptions = ({ gymId }: { gymId: string }) => {
  const { t } = useTranslation();
  const compact = useIsCompact();
  const { page, set } = useUrlState(['tab'] as const);
  const query = usePagedQuery<GymSubscription>({
    queryKey: keys.subscriptions(gymId),
    fetchPage: (p) => api.subscriptions(gymId, p),
    page,
    accumulate: compact,
  });
  const period = (s: GymSubscription) => `${formatDate(s.startDate)} - ${formatDate(s.endDate)}`;
  return (
    <DataTable<GymSubscription>
      rowKey="id"
      query={query}
      page={page}
      onPageChange={(p) => set({ page: p })}
      caption={t('platform.gym.tabs.subscriptions')}
      empty={{ title: t('platform.gym.noSubscriptions') }}
      mobileRender={(s) => (
        <ListCard
          title={s.planName}
          status={<StatusTag status={s.status ?? 'ACTIVE'} />}
          meta={period(s)}
          keyValue={`${formatCurrency(s.amountPaid)} · ${t('platform.gym.recordedOn', { date: formatDate(s.createdAt) })}${s.paymentNote ? ` · ${s.paymentNote}` : ''}`}
        />
      )}
      columns={[
        { title: t('platform.gyms.col.plan'), dataIndex: 'planName' },
        { title: t('platform.gym.period'), key: 'period', render: (_, s) => period(s) },
        { title: t('platform.gyms.col.status'), dataIndex: 'status', render: (v: string) => <StatusTag status={v} /> },
        { title: t('platform.gym.amount'), dataIndex: 'amountPaid', align: 'right', render: (v?: number) => <span className="pp-tabular">{formatCurrency(v)}</span> },
        { title: t('platform.gym.paymentNote'), dataIndex: 'paymentNote', render: (v?: string) => v || '-' },
        { title: t('platform.gym.recorded'), dataIndex: 'createdAt', render: (v: string) => formatDate(v) },
      ]}
    />
  );
};

/** Activate with an optional note; bottom sheet on phone, modal from md. */
const ActivateDialog = ({ open, gym, loading, onSubmit, onCancel }: { open: boolean; gym: string; loading: boolean; onSubmit: (note: string) => void; onCancel: () => void }) => {
  const { t } = useTranslation();
  const phone = useIsPhone();
  const [note, setNote] = useState('');
  useEffect(() => setNote(''), [open]);
  const title = t('platform.danger.activateTitle', { name: gym });
  const footer = (
    <div className="pp-sheet-footer">
      <Button size="large" onClick={onCancel}>
        {t('common.cancel')}
      </Button>
      <Button size="large" type="primary" loading={loading} onClick={() => onSubmit(note.trim())}>
        {t('platform.danger.activate')}
      </Button>
    </div>
  );
  const body = (
    <>
      <p className="pp-muted">{t('platform.danger.activateHint')}</p>
      <label className="pp-field">
        <span className="pp-field__label">
          {t('platform.danger.note')} <span className="pp-field__optional">{t('form.optional')}</span>
        </span>
        <Input.TextArea value={note} onChange={(e) => setNote(e.target.value)} maxLength={500} showCount autoSize={{ minRows: 2, maxRows: 6 }} />
      </label>
    </>
  );
  return phone ? (
    <Sheet open={open} onClose={onCancel} title={title} footer={footer}>
      {body}
    </Sheet>
  ) : (
    <Modal open={open} onCancel={onCancel} title={title} footer={footer} destroyOnHidden>
      {body}
    </Modal>
  );
};

type DangerAction = keyof typeof DANGER_ACTIONS;

/** Hold / Block / Activate, only the ones the current status allows; hidden otherwise (Design.md 7.3). */
export const DangerZone = ({ gym }: { gym: GymDetail }) => {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [open, setOpen] = useState<DangerAction | null>(null);
  const status = gym.status as GymStatus;
  const allowed = (Object.keys(DANGER_ACTIONS) as DangerAction[]).filter((a) => (DANGER_ACTIONS[a] as readonly GymStatus[]).includes(status));

  const run = useMutation({
    mutationFn: ({ action, text }: { action: DangerAction; text: string }) =>
      http.patch<Schemas['GymStatusResponse']>(`/platform/gyms/${gym.id}/${action}`, action === 'activate' ? (text ? { note: text } : undefined) : { reason: text }),
    onSuccess: (data, { action }) => {
      toast.success(
        action === 'activate'
          ? t('platform.danger.activated', { name: gym.name, status: t(`statusNames.${data.status}`) })
          : t(`platform.danger.${action}Done`),
      );
      invalidatePlatform(client);
      setOpen(null);
    },
    onError: (error) => {
      handleActionError(error, client);
      setOpen(null);
    },
  });

  if (!allowed.length) return null;
  const submit = (action: DangerAction) => (text: string) => run.mutate({ action, text });

  return (
    <section className="pp-surface pp-danger-zone pp-danger" aria-labelledby="pp-danger-title">
      <h3 className="pp-section__title" id="pp-danger-title">
        {t('platform.danger.title')}
      </h3>
      {allowed.map((action) => (
        <div key={action} className="pp-danger__row">
          <div className="pp-danger__text">
            <span className="pp-danger__label">{t(`platform.danger.${action}`)}</span>
            <span className="pp-muted">{t(`platform.danger.${action}Desc`)}</span>
          </div>
          <Button danger={action !== 'activate'} onClick={() => setOpen(action)}>
            {t(`platform.danger.${action}`)}
          </Button>
        </div>
      ))}
      <ReasonModal
        open={open === 'hold'}
        title={t('platform.danger.holdTitle', { name: gym.name })}
        description={t('platform.danger.holdHint', { name: gym.name })}
        actionLabel={t('platform.danger.hold')}
        loading={run.isPending}
        onSubmit={submit('hold')}
        onCancel={() => setOpen(null)}
      />
      <ReasonModal
        open={open === 'block'}
        title={t('platform.danger.blockTitle', { name: gym.name })}
        description={t('platform.danger.blockHint')}
        actionLabel={t('platform.danger.block')}
        loading={run.isPending}
        onSubmit={submit('block')}
        onCancel={() => setOpen(null)}
      />
      <ActivateDialog open={open === 'activate'} gym={gym.name ?? ''} loading={run.isPending} onSubmit={submit('activate')} onCancel={() => setOpen(null)} />
    </section>
  );
};

/** Platform gym detail with lifecycle, tabs in ?tab=, Record renewal and the Danger zone (Design.md 8.2). */
const GymDetailPage = () => {
  const { t } = useTranslation();
  const { gymId = '' } = useParams();
  const navigate = useNavigate();
  const { values, set } = useUrlState(['tab'] as const);
  const tab = (TABS as readonly string[]).includes(values.tab) ? values.tab : 'overview';
  const gym = useQuery({ queryKey: keys.gym(gymId), queryFn: () => api.gym(gymId) });

  if (gym.isLoading) return <PageSkeleton variant="detail" />;
  if (gym.error || !gym.data) {
    return (
      <div className="pp-page">
        <PageHeader title={t('platform.gyms.title')} back="/platform/gyms" />
        {toApiError(gym.error).code === 'NOT_FOUND' ? (
          <NotFoundBlock message={t('platform.gym.notFound')} to="/platform/gyms" label={t('platform.gym.backToGyms')} />
        ) : (
          <QueryError error={gym.error} onRetry={() => void gym.refetch()} />
        )}
      </div>
    );
  }

  const g = gym.data;
  const owner = g.owner;
  return (
    <div className="pp-page">
      <PageHeader title={g.name ?? ''} back="/platform/gyms" />
      <header className="pp-gym-head">
        <h2 className="pp-gym-head__name">{g.name}</h2>
        <div className="pp-detail-meta">
          {g.gymCode && (
            <Typography.Text copyable={{ tooltips: [t('platform.common.copy'), t('platform.common.copied')] }} className="pp-code">
              {g.gymCode}
            </Typography.Text>
          )}
          <StatusTag status={g.status ?? 'PENDING'} />
        </div>
        <p className="pp-flush">
          {owner?.fullName ?? g.ownerName}
          {(owner?.phone ?? g.phone) && (
            <>
              {' · '}
              <TelLink phone={owner?.phone ?? g.phone} />
            </>
          )}
          {(owner?.email ?? g.email) && (
            <>
              {' · '}
              <a href={`mailto:${owner?.email ?? g.email}`} className="pp-break">
                {owner?.email ?? g.email}
              </a>
            </>
          )}
        </p>
      </header>
      {g.status === 'PENDING' && (
        <StatusBanner tone="info">
          {t('platform.gym.waiting')} <Link to={`/platform/gym-requests/${g.id}`}>{t('platform.gym.openRequest')}</Link>
        </StatusBanner>
      )}
      <DeletionBanner gym={g} />
      <GymLifecycleTimeline gym={g} />
      {/* A deleted gym has no branches, members or subscriptions left to show (Design.md 8.8) */}
      {g.status !== 'DELETED' && (
        <>
          <div className="pp-tabs-bar pp-scroll-x">
            <Segmented
              value={tab}
              onChange={(v) => set({ tab: v === 'overview' ? null : String(v) })}
              options={TABS.map((key) => ({ value: key, label: t(`platform.gym.tabs.${key}`) }))}
              aria-label={t('platform.gym.sections')}
            />
          </div>
          {tab === 'overview' && <Overview gym={g} />}
          {tab === 'branches' && <Branches gym={g} />}
          {tab === 'subscriptions' && <Subscriptions gymId={gymId} />}
        </>
      )}
      {RENEWABLE.includes(g.status as GymStatus) && (
        <StickyActionBar>
          <Button type="primary" size="large" onClick={() => navigate(`/platform/gyms/${gymId}/renew`)}>
            {t('platform.renew.action')}
          </Button>
        </StickyActionBar>
      )}
      <DangerZone gym={g} />
      <DeletionZone gym={g} />
      <Outlet />
    </div>
  );
};

export default GymDetailPage;
