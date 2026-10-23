import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { Button, Skeleton } from 'antd';
import {
  AimOutlined,
  BellOutlined,
  CalendarOutlined,
  NotificationOutlined,
  CopyOutlined,
  EnvironmentOutlined,
  ExportOutlined,
  IdcardOutlined,
  KeyOutlined,
  LogoutOutlined,
  MobileOutlined,
  RightOutlined,
  SafetyOutlined,
  GiftOutlined,
  ProfileOutlined,
  ScheduleOutlined,
  SettingOutlined,
  TrophyOutlined,
  UserOutlined,
} from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { ThemeSwitch } from '../../../components/PreferenceSwitches';
import { initials } from '../../../components/AccountSheet';
import { toast } from '../../../app/navigation';
import { logout } from '../../../api/session';
import { formatDay, formatMinutes, formatNumber } from '../../../utils/format';
import { showsAttendance, useMyAttendance, useMyDeleteRequest, useHome, useProfile } from '../api';
import { MembershipStateTag } from '../components/MembershipAlert';
import { MemberLanguageSwitch } from '../components/MemberLanguageSwitch';
import { InstallApp } from '../components/InstallApp';
import { usePlanFeatures } from '../../../components/plans/features';
import { directionsUrl } from '../../../components/welcome/GymWelcome';
import '../member.css';

const Row = ({ to, icon, label, detail }: { to: string; icon: ReactNode; label: string; detail?: ReactNode }) => (
  <li>
    <Link to={to} className="pp-hub-row pp-pressable">
      <span className="pp-hub-row__icon" aria-hidden="true">
        {icon}
      </span>
      <span className="pp-hub-row__text">
        <span className="pp-hub-row__label">{label}</span>
        {detail && <span className="pp-hub-row__detail">{detail}</span>}
      </span>
      <RightOutlined className="pp-hub-row__chevron" aria-hidden="true" />
    </Link>
  </li>
);

/** A hub row that leaves the app, e.g. Google Maps directions to the member's branch (D52). */
const ExternalRow = ({ href, icon, label, detail }: { href: string; icon: ReactNode; label: string; detail?: ReactNode }) => (
  <li>
    <a href={href} target="_blank" rel="noopener noreferrer" className="pp-hub-row pp-pressable">
      <span className="pp-hub-row__icon" aria-hidden="true">
        {icon}
      </span>
      <span className="pp-hub-row__text">
        <span className="pp-hub-row__label">{label}</span>
        {detail && <span className="pp-hub-row__detail">{detail}</span>}
      </span>
      <ExportOutlined className="pp-hub-row__chevron" aria-hidden="true" />
    </a>
  </li>
);

/** Profile hub (Design.md 8.5): who you are, then grouped rows to every member setting. */
export const MeHubPage = () => {
  const { t } = useTranslation();
  const features = usePlanFeatures();
  const profile = useProfile();
  const home = useHome();
  const attendance = useMyAttendance();
  const deletion = useMyDeleteRequest();

  if (profile.isLoading) return <PageSkeleton variant="detail" />;
  if (profile.error || !profile.data) return <QueryError error={profile.error} onRetry={() => void profile.refetch()} />;

  const p = profile.data;
  const goals = p.goals;
  const membership = home.data?.membership;
  const unread = home.data?.unreadNotifications ?? 0;
  const place = p.branchLocation;
  const directions = place
    ? directionsUrl({ gymName: p.gymName ?? '', address: place.address, latitude: place.latitude, longitude: place.longitude, mapUrl: place.mapUrl })
    : undefined;

  const copyCode = async () => {
    try {
      await navigator.clipboard.writeText(p.memberCode ?? '');
      toast.success(t('member.me.codeCopied'));
    } catch {
      toast.error(t('member.me.codeNotCopied'));
    }
  };

  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.me.title')} />
      <section className="pp-me-head">
        <span className="pp-avatar pp-me-head__avatar" aria-hidden="true">
          {initials(p.fullName)}
        </span>
        <div className="pp-me-head__who">
          <p className="pp-me-head__name">{p.fullName}</p>
          {p.memberCode && (
            <button type="button" className="pp-me-head__code pp-pressable" onClick={() => void copyCode()} aria-label={t('member.me.copyCode', { code: p.memberCode })}>
              <span className="pp-stat">{p.memberCode}</span>
              <CopyOutlined aria-hidden="true" />
            </button>
          )}
          <p className="pp-me-head__gym">{[p.gymName, p.branchName].filter(Boolean).join(' · ')}</p>
        </div>
      </section>

      <ul className="pp-hub-list">
        <Row
          to="/app/me/membership"
          icon={<IdcardOutlined />}
          label={t('member.me.membership')}
          detail={
            home.isLoading ? (
              <Skeleton.Input active size="small" />
            ) : membership?.state ? (
              <>
                <MembershipStateTag state={membership.state} />
                {membership.paidUntil && ` ${t('member.me.paidUntil', { date: formatDay(membership.paidUntil) })}`}
              </>
            ) : (
              t('member.me.noMembership')
            )
          }
        />
        {directions && (
          <ExternalRow
            href={directions}
            icon={<EnvironmentOutlined />}
            label={t('member.me.directions', { branch: p.branchName ?? p.gymName ?? '' })}
            detail={place?.address ?? undefined}
          />
        )}
        <Row
          to="/app/me/goals"
          icon={<AimOutlined />}
          label={t('member.me.goals')}
          detail={
            goals &&
            t('member.me.goalsSummary', {
              steps: formatNumber(goals.stepGoal),
              sleep: formatMinutes(goals.sleepGoalMinutes),
              water: formatNumber(goals.waterGoal),
            })
          }
        />
        <Row
          to="/app/me/badges"
          icon={<TrophyOutlined />}
          label={t('member.badges.title')}
          detail={home.data?.streak ? t('member.streak.days', { count: home.data.streak, value: formatNumber(home.data.streak) }) : undefined}
        />
        {features.has('REFERRALS') && <Row to="/app/me/invite" icon={<GiftOutlined />} label={t('member.invite.title')} />}
        {features.has('WORKOUT_PLANS') && <Row to="/app/plan" icon={<ProfileOutlined />} label={t('member.plan.title')} />}
        {features.has('CLASSES') && <Row to="/app/classes" icon={<ScheduleOutlined />} label={t('member.classes.title')} />}
        <Row to="/app/me/announcements" icon={<NotificationOutlined />} label={t('member.announcements.title')} />
        {showsAttendance(attendance.data) && (
          <Row to="/app/me/attendance" icon={<CalendarOutlined />} label={t('member.attendance.title')} />
        )}
        <Row to="/app/me/edit" icon={<UserOutlined />} label={t('member.me.details')} />
        <Row
          to="/app/notifications"
          icon={<BellOutlined />}
          label={t('member.me.notifications')}
          detail={unread > 0 ? t('member.me.unread', { count: unread }) : undefined}
        />
        <Row to="/app/me/settings" icon={<SettingOutlined />} label={t('member.me.settings')} />
        <Row to="/app/me/password" icon={<KeyOutlined />} label={t('account.changePassword')} />
        <Row
          to="/app/me/data"
          icon={<SafetyOutlined />}
          label={t('nav.yourData')}
          detail={deletion.data?.status === 'PENDING' ? t('member.data.hubPending') : undefined}
        />
      </ul>

      <section className="pp-hub-prefs" aria-label={t('member.me.preferences')}>
        <div className="pp-hub-pref">
          <span>{t('member.settings.language')}</span>
          <MemberLanguageSwitch />
        </div>
        <div className="pp-hub-pref">
          <span>{t('account.theme')}</span>
          <ThemeSwitch />
        </div>
      </section>

      <div className="pp-hub-actions">
        <InstallApp>
          {(start) => (
            <Button size="large" block icon={<MobileOutlined />} onClick={start}>
              {t('member.install.action')}
            </Button>
          )}
        </InstallApp>
        <Button size="large" block danger icon={<LogoutOutlined />} onClick={() => void logout()}>
          {t('account.logout')}
        </Button>
      </div>
    </div>
  );
};

export default MeHubPage;
