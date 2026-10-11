import { useEffect, type ReactNode } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import { Button } from 'antd';
import { useTranslation } from 'react-i18next';
import { PulseTrace } from '../../components/brand/PulseTrace';
import { useAuthStore } from '../../store/authStore';
import { logout } from '../../api/session';
import './status.css';

/** One heading, one paragraph, at most two actions (Design.md 6.1). */
const StatusPage = ({ title, children, flat = true }: { title: string; children: ReactNode; flat?: boolean }) => {
  useEffect(() => {
    document.title = `${title} · PulsePort`;
  }, [title]);
  return (
    <section className="pp-status" aria-labelledby="pp-status-title">
      <PulseTrace flat={flat} width={160} />
      <h1 id="pp-status-title" className="pp-status__title">
        {title}
      </h1>
      {children}
    </section>
  );
};

/** Log out when a session exists (revokes the refresh token), otherwise back to log in. */
const LeaveAction = () => {
  const { t } = useTranslation();
  const signedIn = useAuthStore((s) => s.status === 'signedIn' || !!s.user);
  return signedIn ? (
    <Button size="large" onClick={() => void logout()}>
      {t('account.logout')}
    </Button>
  ) : (
    <Link to="/login" className="pp-button-link pp-pressable">
      {t('status.backToLogin')}
    </Link>
  );
};

const useStateMessage = () => (useLocation().state as { message?: string } | null)?.message;

export const PendingPage = () => {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const from = params.get('from');
  // Registration passes the owner's email; join passes the gym and branch (8.1)
  const state = useLocation().state as { email?: string; gym?: string; branch?: string } | null;
  const email = state?.email;
  const reviewer = state?.gym ? [state.gym, state.branch].filter(Boolean).join(' · ') : null;
  return (
    <StatusPage title={t('status.pending.title')}>
      <p className="pp-status__body">
        {from === 'join' ? (reviewer ? t('status.pending.memberAt', { reviewer }) : t('status.pending.member')) : from === 'registration' ? t('status.pending.gym') : t('status.pending.any')}{' '}
        {email ? t('status.pending.emailTo', { email }) : t('status.pending.email')}
      </p>
      <LeaveAction />
    </StatusPage>
  );
};

export const RejectedPage = () => {
  const { t } = useTranslation();
  const reason = useStateMessage();
  const role = useAuthStore((s) => s.user?.role);
  return (
    <StatusPage title={t('status.rejected.title')}>
      {reason && <blockquote className="pp-status__quote">{reason}</blockquote>}
      <p className="pp-status__body">
        {role === 'GYM_OWNER' ? t('status.rejected.nextOwner') : t('status.rejected.nextMember')}
      </p>
      <LeaveAction />
    </StatusPage>
  );
};

export const InactivePage = () => {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const branch = params.get('reason') === 'branch';
  return (
    <StatusPage title={t(branch ? 'status.inactive.branchTitle' : 'status.inactive.accountTitle')}>
      <p className="pp-status__body">{t(branch ? 'status.inactive.branch' : 'status.inactive.account')}</p>
      <LeaveAction />
    </StatusPage>
  );
};

const UNAVAILABLE_REASONS = ['blocked', 'on-hold', 'pending-deletion'] as const;

export const UnavailablePage = () => {
  const { t } = useTranslation();
  const [params] = useSearchParams();
  const role = useAuthStore((s) => s.user?.role);
  const raw = params.get('reason');
  const reason = UNAVAILABLE_REASONS.find((r) => r === raw) ?? 'blocked';
  return (
    <StatusPage title={t(`status.unavailable.${reason}`)}>
      <p className="pp-status__body">
        {role === 'GYM_OWNER' ? t('status.unavailable.owner') : t('status.unavailable.staff', { gym: t('status.yourGym') })}
      </p>
      <LeaveAction />
    </StatusPage>
  );
};
