import { Suspense, useState } from 'react';
import { Link, Outlet, useNavigate, useParams } from 'react-router-dom';
import { App, Button, Dropdown, Segmented, Typography } from 'antd';
import { MoreOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { EmptyState, PageHeader, PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { ConfirmDangerModal, ReasonModal, StickyActionBar } from '../../components/ui/controls';
import { StatusTag } from '../../components/StatusTag';
import { initials } from '../../components/AccountSheet';
import { useUrlState } from '../../hooks/useUrlState';
import { formatCurrency, formatDate, formatDateTime, formatDay } from '../../utils/format';
import { invalidateStaff, paidDaysLeft, staffKeys, useMember, useStaff, type MemberDetail, type Membership } from './api';
import { DaysLeftTag, MembershipTag, PhoneLink, usePlanLimitModal } from './components';
import { MemberHealthPanel } from './MemberHealthPanel';
import { FreezeBanner, FreezeHistory } from './FreezeSheet';
import { MemberTraining } from './MemberTraining';
import { MemberPlans } from './FitPlansPage';
import { BodyBalanceCard } from '../workoutLog/BodyBalance';
import { usePlanFeatures } from '../../components/plans/features';
import { ReceiptButton, usePaymentText } from '../../components/receipt/ReceiptButton';
import './staff.css';

const TABS = ['overview', 'membership', 'activity'] as const;

/** Member detail with overview | membership | activity in ?tab= (Design.md 8.4). */
export const MemberDetailPage = () => {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const { base } = useStaff();
  const { values, set } = useUrlState(['tab'] as const);
  const tab = (TABS as readonly string[]).includes(values.tab) ? values.tab : 'overview';
  const member = useMember(id);
  const navigate = useNavigate();
  const back = `${base}/members`;

  if (member.isLoading)
    return (
      <div className="pp-page">
        <PageHeader title={t('staff.members.title')} back={back} />
        <PageSkeleton variant="detail" />
      </div>
    );
  if (member.error || !member.data) {
    const notFound = toApiError(member.error).code === 'NOT_FOUND';
    return (
      <div className="pp-page">
        <PageHeader title={t('staff.members.title')} back={back} />
        {notFound ? (
          <EmptyState
            title={t('staff.member.notFound')}
            action={
              <Link className="pp-button-link pp-pressable" to={back}>
                {t('staff.member.backToMembers')}
              </Link>
            }
          />
        ) : (
          <QueryError error={member.error} onRetry={() => void member.refetch()} />
        )}
      </div>
    );
  }

  const m = member.data;
  return (
    <div className="pp-page">
      <PageHeader title={m.fullName ?? ''} back={back} />
      <MemberHeader member={m} />
      {m.freeze && <FreezeBanner memberId={m.id!} freeze={m.freeze} />}
      <div className="pp-staff-tabs">
        <Segmented
          value={tab}
          onChange={(v) => set({ tab: v === 'overview' ? null : String(v) })}
          options={TABS.map((key) => ({ value: key, label: t(`staff.member.tabs.${key}`) }))}
        />
      </div>
      {tab === 'overview' && <Overview member={m} />}
      {tab === 'membership' && <MembershipTab member={m} />}
      {tab === 'activity' && (
        <>
          <MemberHealthPanel memberId={id} member={m} />
          {/* The member's body balance, read-only (D95) */}
          <BodyBalanceCard memberId={id} />
        </>
      )}
      {m.status === 'ACTIVE' && (
        <StickyActionBar>
          <Button type="primary" size="large" onClick={() => navigate('renew')}>
            {t('staff.renew.submit')}
          </Button>
        </StickyActionBar>
      )}
      <Suspense fallback={null}>
        <Outlet />
      </Suspense>
    </div>
  );
};

/** Initials, name, copyable code, status, coverage, branch (owner), phone and More (7.3). */
const MemberHeader = ({ member: m }: { member: MemberDetail }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { isOwner } = useStaff();
  const features = usePlanFeatures();
  const canFreeze = features.has('FREEZE') && m.status === 'ACTIVE' && !!m.currentMembership && !m.freeze;
  return (
    <header className="pp-member-header">
      <span className="pp-member-header__avatar" aria-hidden="true">
        {initials(m.fullName)}
      </span>
      <div className="pp-member-header__text">
        <p className="pp-member-header__name">{m.fullName}</p>
        <Typography.Text copyable={{ text: m.memberCode, tooltips: [t('staff.member.copyCode'), t('staff.member.copied')] }} className="pp-member-header__code">
          {m.memberCode}
        </Typography.Text>
        <div className="pp-member-header__tags">
          <StatusTag status={m.status ?? 'ACTIVE'} />
          <MembershipTag state={m.membershipState} />
          {m.currentMembership?.daysLeft != null && <DaysLeftTag days={paidDaysLeft(m.currentMembership.daysLeft, m.currentMembership.endDate, m.paidUntil)} />}
        </div>
        <p className="pp-member-header__meta">
          <PhoneLink phone={m.phone} />
          {isOwner && m.branchName && <span> · {m.branchName}</span>}
        </p>
      </div>
      <Dropdown
        trigger={['click']}
        menu={{
          items: [
            { key: 'edit', label: t('common.edit'), onClick: () => navigate('edit') },
            ...(canFreeze ? [{ key: 'freeze', label: t('staff.freeze.action'), onClick: () => navigate('freeze') }] : []),
            ...(isOwner && m.status === 'ACTIVE'
              ? [{ key: 'transfer', label: t('staff.transfer.action'), onClick: () => navigate('transfer') }]
              : []),
            ...(isOwner ? [{ key: 'transfers', label: t('staff.transfer.history'), onClick: () => navigate(`/owner/transfers?memberId=${m.id}`) }] : []),
          ],
        }}
      >
        <Button type="text" className="pp-icon-btn" icon={<MoreOutlined />} aria-label={t('staff.member.more')} />
      </Dropdown>
    </header>
  );
};

const Overview = ({ member: m }: { member: MemberDetail }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const planLimit = usePlanLimitModal();
  const [confirming, setConfirming] = useState(false);
  const p = m.profile;
  const deactivate = m.status === 'ACTIVE';

  const status = useMutation({
    mutationFn: () => http.patch(`/manage/members/${m.id}/status`, { status: deactivate ? 'INACTIVE' : 'ACTIVE' }),
    onSuccess: () => {
      void message.success(deactivate ? t('staff.member.deactivated', { name: m.fullName }) : t('staff.member.activated', { name: m.fullName }), 2.5);
      setConfirming(false);
      invalidateStaff(client);
    },
    onError: (error) => {
      const apiError = toApiError(error);
      setConfirming(false);
      if (apiError.code === 'PLAN_LIMIT_REACHED') return void planLimit(apiError.message);
      void message.error(apiError.message ?? t('errors.generic'), 5);
      if (apiError.code === 'INVALID_STATUS_TRANSITION') invalidateStaff(client);
    },
  });

  const row = (label: string, value: React.ReactNode) => (
    <div>
      <dt>{label}</dt>
      <dd>{value ?? '-'}</dd>
    </div>
  );

  return (
    <>
      <Section title={t('staff.member.contact')} id="pp-member-contact">
        <dl className="pp-kv">
          {row(t('staff.member.email'), m.email)}
          {row(t('staff.members.phone'), <PhoneLink phone={m.phone} />)}
          {row(t('staff.member.gender'), p?.gender ? t(`staff.gender.${p.gender}`) : null)}
          {row(t('staff.member.dob'), p?.dateOfBirth ? formatDate(p.dateOfBirth) : null)}
          {row(t('staff.member.emergency'), p?.emergencyContact ? <PhoneLink phone={p.emergencyContact} /> : null)}
          {row(t('staff.member.height'), p?.heightCm ? t('staff.member.cm', { value: p.heightCm }) : null)}
          {row(t('staff.member.goal'), p?.fitnessGoal ? t(`staff.goal.${p.fitnessGoal}`) : null)}
          {row(
            t('staff.member.consent'),
            p?.healthDataConsent ? t('staff.member.consentGiven', { date: formatDate(p.consentAt) }) : t('staff.member.consentNot'),
          )}
          {row(t('staff.member.approvedOn'), m.approvedAt ? formatDate(m.approvedAt) : null)}
          {row(t('staff.member.lastLogin'), m.lastLoginAt ? formatDateTime(m.lastLoginAt) : t('staff.member.never'))}
        </dl>
      </Section>
      <Section title={t('staff.member.dangerZone')} id="pp-member-danger">
        <div className="pp-surface pp-danger-zone pp-staff-danger">
          <p className="pp-muted">{deactivate ? t('staff.member.deactivateHint') : t('staff.member.activateHint')}</p>
          <Button danger={deactivate} loading={!deactivate && status.isPending} onClick={() => (deactivate ? setConfirming(true) : status.mutate())}>
            {deactivate ? t('staff.member.deactivate') : t('staff.member.activate')}
          </Button>
        </div>
      </Section>
      <ConfirmDangerModal
        open={confirming}
        title={t('staff.member.deactivateTitle', { name: m.fullName })}
        consequences={[t('staff.member.deactivateBody', { name: m.fullName })]}
        confirmText={t('staff.member.deactivate')}
        loading={status.isPending}
        onConfirm={() => status.mutate()}
        onCancel={() => setConfirming(false)}
      />
    </>
  );
};

const MembershipTab = ({ member: m }: { member: MemberDetail }) => {
  const { t } = useTranslation();
  const paymentText = usePaymentText();
  const features = usePlanFeatures();
  const { message } = App.useApp();
  const client = useQueryClient();
  const [cancelling, setCancelling] = useState<Membership | null>(null);
  const history = useQuery({
    queryKey: staffKeys.memberships(String(m.id)),
    queryFn: () => http.get<Membership[]>(`/manage/members/${m.id}/memberships`),
  });
  const cancel = useMutation({
    mutationFn: ({ id, reason }: { id: number; reason: string }) => http.patch(`/manage/memberships/${id}/cancel`, { reason }),
    onSuccess: () => {
      void message.success(t('staff.membership.cancelled'), 2.5);
      setCancelling(null);
      invalidateStaff(client);
    },
    onError: (error) => {
      const apiError = toApiError(error);
      void message.error(apiError.message ?? t('errors.generic'), 5);
      setCancelling(null);
      if (apiError.code === 'INVALID_STATUS_TRANSITION') invalidateStaff(client);
    },
  });

  return (
    <>
      <Section title={t('staff.membership.current')} id="pp-membership-current">
        <div className="pp-surface">
          {m.currentMembership ? (
            <dl className="pp-kv">
              <div>
                <dt>{t('staff.members.plan')}</dt>
                <dd>{m.currentMembership.planName}</dd>
              </div>
              <div>
                <dt>{t('staff.membership.paidUntil')}</dt>
                <dd>{formatDay(m.paidUntil)}</dd>
              </div>
              <div>
                <dt>{t('staff.membership.daysLeft')}</dt>
                <dd className="pp-stat">{m.currentMembership.daysLeft != null && paidDaysLeft(m.currentMembership.daysLeft, m.currentMembership.endDate, m.paidUntil)}</dd>
              </div>
            </dl>
          ) : (
            <p className="pp-muted">{t('staff.membership.noneCurrent')}</p>
          )}
        </div>
      </Section>
      {features.has('PERSONAL_TRAINING') && <MemberTraining memberId={m.id!} />}
      {features.has('WORKOUT_PLANS') && <MemberPlans memberId={m.id!} />}
      {features.has('FREEZE') && <FreezeHistory memberId={m.id!} />}
      <Section title={t('staff.membership.history')} id="pp-membership-history">
        {history.isLoading ? (
          <PageSkeleton variant="list" />
        ) : history.error ? (
          <QueryError error={history.error} onRetry={() => void history.refetch()} />
        ) : !history.data?.length ? (
          <p className="pp-muted">{t('staff.membership.empty')}</p>
        ) : (
          <ul className="pp-staff-list" aria-label={t('staff.membership.history')}>
            {history.data.map((ms) => (
              <li key={ms.id} className={`pp-surface pp-staff-card${ms.status === 'CANCELLED' ? ' pp-staff-card--muted' : ''}`}>
                <div className="pp-staff-card__top">
                  <span className="pp-staff-card__title">{ms.planName}</span>
                  <StatusTag status={ms.status ?? 'ACTIVE'} />
                </div>
                <p className="pp-staff-card__meta">
                  {t('staff.membership.period', { from: formatDate(ms.startDate), to: formatDate(ms.endDate) })}
                  {ms.amount != null && ` · ${formatCurrency(ms.amount)}`}
                </p>
                {ms.amount != null && <p className="pp-staff-card__meta">{t('staff.membership.paidBy', { payment: paymentText(ms) })}</p>}
                {ms.notes && <p className="pp-staff-card__meta">{ms.notes}</p>}
                {ms.status === 'CANCELLED' && (
                  <p className="pp-staff-card__meta">
                    {t('staff.membership.cancelledOn', { date: formatDate(ms.cancelledAt), reason: ms.cancelReason })}
                  </p>
                )}
                {(ms.status === 'ACTIVE' || ms.receiptNo != null) && (
                  <div className="pp-staff-card__actions">
                    {ms.status === 'ACTIVE' && (
                      <Button type="text" danger onClick={() => setCancelling(ms)}>
                        {t('staff.membership.cancel')}
                      </Button>
                    )}
                    {ms.receiptNo != null && <ReceiptButton scope="manage" membershipId={ms.id!} receiptNo={ms.receiptNo!} />}
                  </div>
                )}
              </li>
            ))}
          </ul>
        )}
      </Section>
      <ReasonModal
        open={!!cancelling}
        title={t('staff.membership.cancelTitle', { plan: cancelling?.planName })}
        actionLabel={t('staff.membership.cancel')}
        minLength={2}
        loading={cancel.isPending}
        onSubmit={(reason) => cancelling?.id && cancel.mutate({ id: cancelling.id, reason })}
        onCancel={() => setCancelling(null)}
      />
    </>
  );
};
