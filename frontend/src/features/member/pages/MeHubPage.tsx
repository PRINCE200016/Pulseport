import type { ReactNode } from 'react';
import { isAppUi } from '../../memberApp/game';
import { Link, useNavigate } from 'react-router-dom';
import { Button } from 'antd';
import {
  BellOutlined,
  ControlOutlined,
  CopyOutlined,
  KeyOutlined,
  LogoutOutlined,
  MobileOutlined,
  QuestionCircleOutlined,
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
import { useMyDeleteRequest, useHome, useProfile } from '../api';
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

/** Me (Design.md 8.5, D63): who you are and the account; gym features are tiles on Home. */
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

      {/* Account only (D63): every gym feature is a tile on Home */}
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
