import { useEffect } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { HomeOutlined, NodeIndexOutlined, PlusOutlined, TrophyOutlined, UserOutlined } from '@ant-design/icons';
import { NotificationBell } from '../../components/NotificationBell';
import { OfflineBar } from '../../components/StatusBanner';
import { TopbarBack } from '../../components/nav/TopbarBack';
import { useChromeBack } from '../../app/chrome';
import { useRouteEnter } from '../../components/motion/useRouteEnter';
import { useHealthSyncOnOpen } from '../../native/healthSync';
import '../../layouts/shell.css';
import '../../i18n/strings/member';
import './i18n';
import './memberApp.css';
import { WorkoutDraftSync } from '../workoutLog/QuickLogSheet';

const TABS = [
  { to: '/app', labelKey: 'app.tab.today', icon: <HomeOutlined /> },
  {
    to: '/app/journey',
    labelKey: 'app.tab.journey',
    icon: <NodeIndexOutlined />,
  },
  {
    to: '/app/log',
    labelKey: 'app.tab.log',
    icon: <PlusOutlined />,
    plus: true,
  },
  { to: '/app/stats', labelKey: 'app.tab.stats', icon: <TrophyOutlined /> },
  { to: '/app/me', labelKey: 'app.tab.me', icon: <UserOutlined /> },
];
/** Screens drawn edge to edge by the app UI itself (no tab bar). */
const FULL_SCREEN = ['/app/workout', '/app/punched'];
/** Screens with their own app header; every other member page keeps the classic top bar with Back. */
const APP_SCREENS = ['/app', '/app/journey', '/app/log', '/app/stats'];

/**
 * Member shell of the Android app (v3, D87): a floating tab bar with Log in the middle. The app's
 * own screens draw their headers; the classic member pages (Me, membership, classes, ...) keep a
 * slim top bar with Back so nothing is lost.
 */
export const MemberAppLayout = () => {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const mainRef = useRouteEnter<HTMLElement>();
  const back = useChromeBack();
  useHealthSyncOnOpen();
  const active = (to: string) => (to === '/app' ? pathname === '/app' : pathname === to || pathname.startsWith(`${to}/`));
  const current = TABS.find((tab) => active(tab.to));
  const full = FULL_SCREEN.some((p) => pathname.startsWith(p));
  const appScreen = APP_SCREENS.includes(pathname);

  useEffect(() => {
    document.title = `${current ? t(current.labelKey) : t('app.name')} · SYNO`;
  }, [current, t]);

  if (full)
    return (
      <div className="pp-app">
        <main id="main" className="pp-app__main pp-app__main--bare" tabIndex={-1} ref={mainRef}>
          <Outlet />
        </main>
      </div>
    );

  return (
    <div className={appScreen ? 'pp-app' : 'pp-app pp-shell pp-member'}>
      <a className="pp-skip-link" href="#main">
        {t('nav.skipToContent')}
      </a>
      <div className={appScreen ? undefined : 'pp-shell__column'}>
        {!appScreen && (
          <header className="pp-topbar">
            <span className="pp-topbar__title">
              {pathname === '/app/me' ? <span className="pp-app-me-title">{t('app.tab.me')}</span> : <TopbarBack to={back} home="/app" />}
            </span>
            <NotificationBell to="/app/notifications" />
          </header>
        )}
        <OfflineBar />
        <main id="main" className={appScreen ? 'pp-app__main' : 'pp-shell__main pp-app__classic'} tabIndex={-1} ref={mainRef}>
          <Outlet />
        </main>
      </div>
      <nav className="pp-app-tabs" aria-label={t('app.tab.label')}>
        {TABS.map((tab) => (
          <Link
            key={tab.to}
            to={tab.to}
            className={`pp-app-tab${tab.plus ? ' pp-app-tab--plus' : ''}`}
            aria-current={active(tab.to) ? 'page' : undefined}
            aria-label={t(tab.labelKey)}
          >
            <span className="pp-app-tab__ic" aria-hidden="true">
              {tab.icon}
            </span>
            {!tab.plus && t(tab.labelKey)}
          </Link>
        ))}
      </nav>
      {/* Blurs and blocks the strip under the floating bar */}
      <div className="pp-nav-shield" aria-hidden="true" />
      <WorkoutDraftSync />
    </div>
  );
};
