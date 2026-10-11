import { useEffect, useState } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import { Menu } from 'antd';
import { ArrowLeftOutlined, EllipsisOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { useAuthStore, homeFor } from '../store/authStore';
import { ROLE_NAV, isActive, type StaffRole } from './roleNav';
import { BottomNav, NavRail } from '../components/nav/BottomNav';
import { Sheet } from '../components/Sheet';
import { AccountSheet, initials } from '../components/AccountSheet';
import { NotificationBell } from '../components/NotificationBell';
import { OfflineBar, StatusBanner } from '../components/StatusBanner';
import { Logo } from '../components/brand/PulseTrace';
import { useChromeBack, useChromeTitle } from '../app/chrome';
import './shell.css';

/**
 * One implementation for the Platform, Owner and Branch shells (Design.md 6.2, 6.4): bottom nav on
 * phone, navigation rail on tablet, sider on desktop. The role picks the items and the banner copy.
 */
export const AdminLayout = ({ role }: { role: StaffRole }) => {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const user = useAuthStore((s) => s.user);
  const gymStatus = useAuthStore((s) => s.gymStatus);
  const [moreOpen, setMoreOpen] = useState(false);
  const [accountOpen, setAccountOpen] = useState(false);

  const home = homeFor(role);
  const items = ROLE_NAV[role];
  const primary = items.filter((item) => item.primary);
  const overflow = items.filter((item) => !item.primary);
  const current = items.find((item) => isActive(item, pathname, home));
  const pageTitle = useChromeTitle();
  const back = useChromeBack();
  const title = pageTitle ?? (current ? t(current.labelKey) : t('app.name'));

  useEffect(() => {
    document.title = `${title} · PulsePort`;
  }, [title]);

  const navEntries = primary.map((item) => ({
    to: item.to,
    label: t(item.shortKey ?? item.labelKey),
    icon: item.icon,
    active: isActive(item, pathname, home),
  }));
  const more = {
    label: t('nav.more'),
    icon: <EllipsisOutlined />,
    onOpen: () => setMoreOpen(true),
    expanded: moreOpen,
  };

  // GRACE banner copy per role (6.4); Platform Admins are never subject to gym checks
  const graceCopy =
    gymStatus === 'GRACE' && role !== 'PLATFORM_ADMIN'
      ? t(role === 'GYM_OWNER' ? 'grace.owner' : 'grace.branchAdmin')
      : null;

  return (
    <div className="pp-shell pp-shell--admin">
      <a className="pp-skip-link" href="#main">
        {t('nav.skipToContent')}
      </a>

      <aside className="pp-sider" aria-label={t('nav.main')}>
        <Link to={home} className="pp-sider__brand" aria-label={t('nav.homeLink')}>
          <Logo />
        </Link>
        <Menu
          mode="inline"
          selectedKeys={current ? [current.to] : []}
          items={items.flatMap((item) => [
            ...(item.groupStart ? [{ type: 'divider' as const, key: `${item.to}-divider` }] : []),
            { key: item.to, icon: item.icon, label: <Link to={item.to}>{t(item.labelKey)}</Link> },
          ])}
        />
      </aside>

      <NavRail
        items={navEntries}
        more={more}
        header={
          <Link to={home} className="pp-icon-btn" aria-label={t('nav.homeLink')}>
            <Logo wordmark={false} />
          </Link>
        }
      />

      <div className="pp-shell__column">
        <header className="pp-topbar">
          {back ? (
            <Link to={back} className="pp-icon-btn pp-pressable pp-topbar__back" aria-label={t('nav.back')}>
              <ArrowLeftOutlined />
            </Link>
          ) : (
            <span className="pp-topbar__logo">
              <Logo wordmark={false} />
            </span>
          )}
          <h1 className={`pp-topbar__title${pageTitle ? ' pp-topbar__title--page' : ''}`}>{title}</h1>
          {role === 'PLATFORM_ADMIN' && <span className="pp-topbar__context">{t('nav.platformContext')}</span>}
          <NotificationBell to={`${home}/notifications`} />
          <button
            type="button"
            className="pp-icon-btn pp-pressable"
            aria-label={t('account.open')}
            aria-haspopup="dialog"
            aria-expanded={accountOpen}
            onClick={() => setAccountOpen(true)}
          >
            <span className="pp-avatar">{initials(user?.fullName)}</span>
          </button>
        </header>

        <OfflineBar />
        {graceCopy && <StatusBanner tone="warning">{graceCopy}</StatusBanner>}

        <main id="main" className="pp-shell__main" tabIndex={-1}>
          <Outlet />
        </main>
      </div>

      <BottomNav items={navEntries} more={more} />

      <Sheet open={moreOpen} onClose={() => setMoreOpen(false)} title={t('nav.more')}>
        <ul className="pp-sheet-list">
          {overflow.map((item) => (
            <li key={item.to}>
              <Link
                to={item.to}
                className="pp-sheet-row"
                aria-current={isActive(item, pathname, home) ? 'page' : undefined}
                onClick={() => setMoreOpen(false)}
              >
                {item.icon}
                {t(item.labelKey)}
              </Link>
            </li>
          ))}
          <li className="pp-sheet-divider" role="separator" />
          <li>
            <button
              type="button"
              className="pp-sheet-row"
              onClick={() => {
                setMoreOpen(false);
                setAccountOpen(true);
              }}
            >
              <span className="pp-avatar" aria-hidden="true">
                {initials(user?.fullName)}
              </span>
              {t('account.title')}
            </button>
          </li>
        </ul>
      </Sheet>
      <AccountSheet open={accountOpen} onClose={() => setAccountOpen(false)} />
    </div>
  );
};
