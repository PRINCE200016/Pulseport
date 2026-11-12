import type { ReactNode } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Button } from 'antd';
import {
  AimOutlined,
  BarChartOutlined,
  BellOutlined,
  CalendarOutlined,
  CommentOutlined,
  ControlOutlined,
  CopyOutlined,
  FileTextOutlined,
  GiftOutlined,
  IdcardOutlined,
  KeyOutlined,
  LogoutOutlined,
  MobileOutlined,
  NotificationOutlined,
  ProfileOutlined,
  QuestionCircleOutlined,
  ReadOutlined,
  ScheduleOutlined,
  RightOutlined,
  SafetyOutlined,
  SettingOutlined,
  UserOutlined,
} from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { ThemeSwitch } from '../../../components/PreferenceSwitches';
import { initials } from '../../../components/AccountSheet';
import { toast } from '../../../app/navigation';
import { logout } from '../../../api/session';
import { usePlanFeatures } from '../../../components/plans/features';
import { formatDay } from '../../../utils/format';
import { isAppUi } from '../../memberApp/game';
import { showsAttendance, useMyAttendance, useMyDeleteRequest, useHome, useProfile } from '../api';
import { MemberLanguageSwitch } from '../components/MemberLanguageSwitch';
import { InstallApp } from '../components/InstallApp';
import { resetGuide } from '../../../components/guide/FirstUseGuide';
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

/**
 * The gym features grouped as rows (D93), for the Android app UI (v3), whose Today has no feature
 * tiles. Rows for features the gym's plan does not include are left out, as on the classic Home.
 */
const AppHubGroups = () => {
  const { t } = useTranslation();
  const features = usePlanFeatures();
  const home = useHome().data;
  const attendance = useMyAttendance();
  if (features.loading) return null;
  const paidUntil = home?.membership?.paidUntil;
  const groups: { key: string; rows: (false | { to: string; icon: ReactNode; label: string; detail?: string })[] }[] = [
    {
      key: 'gym',
      rows: [
        {
          to: '/app/me/membership',
          icon: <IdcardOutlined />,
          label: t('member.me.rows.membership'),
          detail: paidUntil ? t('member.tiles.membershipUntil', { date: formatDay(paidUntil) }) : t('member.me.rows.membershipHint'),
        },
        features.has('CLASSES') && { to: '/app/classes', icon: <ScheduleOutlined />, label: t('member.tiles.classes'), detail: t('member.tiles.classesHint') },
        showsAttendance(attendance.data) && { to: '/app/me/attendance', icon: <CalendarOutlined />, label: t('member.me.rows.visits') },
        { to: '/app/me/announcements', icon: <NotificationOutlined />, label: t('member.tiles.announcements') },
      ],
    },
    {
      key: 'plan',
      rows: [
        features.has('WORKOUT_PLANS') && { to: '/app/plan?kind=DIET', icon: <ProfileOutlined />, label: t('member.me.rows.diet') },
        { to: '/app/me/goals', icon: <AimOutlined />, label: t('member.tiles.goals'), detail: t('member.tiles.goalsHint') },
      ],
    },
    {
      key: 'progress',
      rows: [
        { to: '/app/progress', icon: <BarChartOutlined />, label: t('member.me.rows.charts') },
        { to: '/app/progress#weekly', icon: <ReadOutlined />, label: t('member.me.rows.recap') },
        { to: '/app/me/reports', icon: <FileTextOutlined />, label: t('member.reports.title'), detail: t('member.reports.rowHint') },
      ],
    },
    {
      key: 'more',
      rows: [
        features.has('REFERRALS') && { to: '/app/me/invite', icon: <GiftOutlined />, label: t('member.tiles.invite'), detail: t('member.tiles.inviteHint') },
        { to: '/app/buddy', icon: <CommentOutlined />, label: t('member.me.rows.buddy') },
      ],
    },
  ];
  return (
    <>
      {groups.map((group) => {
        const rows = group.rows.filter((r): r is { to: string; icon: ReactNode; label: string; detail?: string } => !!r);
        if (!rows.length) return null;
        return (
          <section key={group.key} className="pp-hub-group" aria-labelledby={`pp-hub-${group.key}`}>
            <h2 id={`pp-hub-${group.key}`} className="pp-hub-group__title">
              {t(`member.me.groups.${group.key}`)}
            </h2>
            <ul className="pp-hub-list">
              {rows.map((r) => (
                <Row key={r.to} {...r} />
              ))}
            </ul>
          </section>
        );
      })}
    </>
  );
};

/** Me (Design.md 8.5, D63): who you are and the account; gym features are tiles on Home (rows in the app UI, D93). */
export const MeHubPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const profile = useProfile();
  const home = useHome();
  const deletion = useMyDeleteRequest();

  if (profile.isLoading) return <PageSkeleton variant="detail" />;
  if (profile.error || !profile.data) return <QueryError error={profile.error} onRetry={() => void profile.refetch()} />;

  const p = profile.data;
  const unread = home.data?.unreadNotifications ?? 0;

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

      {isAppUi() && <AppHubGroups />}

      {/* Account (D63); on the website every gym feature is a tile on Home */}
      {isAppUi() && (
        <h2 className="pp-hub-group__title">
          <FileTextOutlined aria-hidden="true" /> {t('member.me.groups.account')}
        </h2>
      )}
      <ul className="pp-hub-list">
        <Row to="/app/me/edit" icon={<UserOutlined />} label={t('member.me.details')} />
        <Row
          to="/app/notifications"
          icon={<BellOutlined />}
          label={t('member.me.notifications')}
          detail={unread > 0 ? t('member.me.unread', { count: unread }) : undefined}
        />
        <Row to="/app/me/settings" icon={<SettingOutlined />} label={t('member.me.settings')} />
        <Row to="/app/setup" icon={<ControlOutlined />} label={t('member.setup.hubRow')} />
        {/* The first-use guide belongs to the classic Home; the Android app (v3) has its own Today */}
        {!isAppUi() && (
        <li>
          <button type="button" className="pp-hub-row pp-pressable" onClick={() => {
              navigate('/app');
              resetGuide('MEMBER');
            }}>
            <span className="pp-hub-row__icon" aria-hidden="true">
              <QuestionCircleOutlined />
            </span>
            <span className="pp-hub-row__text">
              <span className="pp-hub-row__label">{t('guide.again')}</span>
            </span>
          </button>
        </li>
        )}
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
