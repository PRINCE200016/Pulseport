import { useEffect } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { CommentOutlined, HomeOutlined, LineChartOutlined, PlusOutlined, UserOutlined } from '@ant-design/icons';
import { useAuthStore } from '../store/authStore';
import { BottomNav } from '../components/nav/BottomNav';
import { NotificationBell } from '../components/NotificationBell';
import { OfflineBar } from '../components/StatusBanner';
import { Logo } from '../components/brand/PulseTrace';
import { initials } from '../components/AccountSheet';
import './shell.css';
import '../i18n/strings/member';

const TABS = [
  { to: '/app', labelKey: 'nav.home', icon: <HomeOutlined /> },
  { to: '/app/log', labelKey: 'nav.log', icon: <PlusOutlined />, className: 'pp-bottomnav__item--log' },
  { to: '/app/buddy', labelKey: 'nav.buddy', icon: <CommentOutlined /> },
  { to: '/app/progress', labelKey: 'nav.progress', icon: <LineChartOutlined /> },
  { to: '/app/me', labelKey: 'nav.profile', icon: <UserOutlined /> },
];

/**
 * Member shell (Design.md 6.3): app-like on every width, five tabs with Log as the one filled
 * colour, content max 520 px. Members never see the gym GRACE banner.
 */
export const MemberLayout = () => {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const user = useAuthStore((s) => s.user);
  const active = (to: string) => (to === '/app' ? pathname === '/app' : pathname === to || pathname.startsWith(`${to}/`));
  const current = TABS.find((tab) => active(tab.to));

  useEffect(() => {
    document.title = `${current ? t(current.labelKey) : t('app.name')} · PulsePort`;
  }, [current, t]);

  return (
    <div className="pp-shell pp-member">
      <a className="pp-skip-link" href="#main">
        {t('nav.skipToContent')}
      </a>
      <div className="pp-shell__column">
        <header className="pp-topbar">
          {/* GymBrandSlot (Design.md 2.3): the gym's logo replaces this once branding exists */}
          <Link to="/app" className="pp-topbar__title" aria-label={t('nav.homeLink')}>
            <Logo />
          </Link>
          <NotificationBell to="/app/notifications" />
          <Link to="/app/me" className="pp-icon-btn pp-pressable" aria-label={t('nav.profile')}>
            <span className="pp-avatar" aria-hidden="true">
              {initials(user?.fullName)}
            </span>
          </Link>
        </header>
        <OfflineBar />
        <main id="main" className="pp-shell__main" tabIndex={-1}>
          <Outlet />
        </main>
      </div>
      <BottomNav
        items={TABS.map((tab) => ({
          to: tab.to,
          label: t(tab.labelKey),
          icon: tab.icon,
          active: active(tab.to),
          className: tab.className,
        }))}
      />
    </div>
  );
};
