import { useEffect } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { CommentOutlined, HomeOutlined, LineChartOutlined, PlusOutlined, UserOutlined } from '@ant-design/icons';
import { useAuthStore } from '../store/authStore';
import { BottomNav } from '../components/nav/BottomNav';
import { NotificationBell } from '../components/NotificationBell';
import { OfflineBar } from '../components/StatusBanner';
import { GymBrandSlot } from '../components/brand/GymBrandSlot';
import { initials } from '../components/AccountSheet';
import { useRouteEnter } from '../components/motion/useRouteEnter';
import { useHealthSyncOnOpen } from '../native/healthSync';
import { TopbarBack } from '../components/nav/TopbarBack';
import { useChromeBack } from '../app/chrome';
import './shell.css';
import '../i18n/strings/member';
import { WorkoutDraftSync } from '../features/workoutLog/QuickLogSheet';

const TABS = [
  { to: '/app', labelKey: 'nav.home', icon: <HomeOutlined /> },
  { to: '/app/log', labelKey: 'nav.log', icon: <PlusOutlined />, className: 'pp-bottomnav__item--log' },
  { to: '/app/buddy', labelKey: 'nav.buddy', icon: <CommentOutlined /> },
  { to: '/app/progress', labelKey: 'nav.progress', icon: <LineChartOutlined /> },
  { to: '/app/me', labelKey: 'nav.me', icon: <UserOutlined /> },
];

/**
 * Member shell (Design.md 6.3): app-like on every width, five tabs with Log as the one filled
 * colour, content max 520 px. Members never see the gym GRACE banner.
 */
export const MemberLayout = () => {
  const { t } = useTranslation();
  const mainRef = useRouteEnter<HTMLElement>();
  const { pathname } = useLocation();
  const user = useAuthStore((s) => s.user);
  const active = (to: string) => (to === '/app' ? pathname === '/app' : pathname === to || pathname.startsWith(`${to}/`));
  const current = TABS.find((tab) => active(tab.to));
  // Screens that are not a tab show a back arrow in place of the gym brand (D63)
  const onTab = TABS.some((tab) => pathname === tab.to);
  const back = useChromeBack();
  // Android app with Sync from phone on: send the phone's data when the app opens (M7.12)
  useHealthSyncOnOpen();

  useEffect(() => {
    document.title = `${current ? t(current.labelKey) : t('app.name')} · SYNO`;
  }, [current, t]);

  return (
    <div className="pp-shell pp-member">
      <a className="pp-skip-link" href="#main">
        {t('nav.skipToContent')}
      </a>
      <div className="pp-shell__column">
        <header className="pp-topbar">
          {onTab ? (
            /* Gym logo and name when the gym has them (Design.md 2.3, 8.8) */
            <Link to="/app" className="pp-topbar__title" aria-label={t('nav.homeLink')}>
              <GymBrandSlot />
            </Link>
          ) : (
            <span className="pp-topbar__title">
              <TopbarBack to={back} home="/app" />
            </span>
          )}
          <NotificationBell to="/app/notifications" />
          <Link to="/app/me" className="pp-icon-btn pp-pressable" aria-label={t('nav.profile')}>
            <span className="pp-avatar" aria-hidden="true">
              {initials(user?.fullName)}
            </span>
          </Link>
        </header>
        <OfflineBar />
        <main id="main" className="pp-shell__main" tabIndex={-1} ref={mainRef}>
          <Outlet />
        </main>
      </div>
      <WorkoutDraftSync />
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
