import { useEffect, useState } from 'react';
import { Link, Outlet, useLocation } from 'react-router-dom';
import { Badge, Menu } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { http, type Schemas } from '../api/http';
import { formatDay } from '../utils/format';
import { EllipsisOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { useAuthStore, homeFor } from '../store/authStore';
import { NAV_GROUPS, ROLE_NAV, isActive, type StaffRole } from './roleNav';
import { BottomNav, NavRail } from '../components/nav/BottomNav';
import { MoreSheet } from '../components/nav/MoreSheet';
import { TopbarBack } from '../components/nav/TopbarBack';
import { AccountSheet, initials } from '../components/AccountSheet';
import { NotificationBell } from '../components/NotificationBell';
import { OfflineBar, StatusBanner } from '../components/StatusBanner';
import { Logo } from '../components/brand/PulseTrace';
import { useChromeBack, useChromeTitle } from '../app/chrome';
import { useRouteEnter } from '../components/motion/useRouteEnter';
import './shell.css';
import '../i18n/strings/admin';

/**
 * One implementation for the Platform, Owner and Branch shells (Design.md 6.2, 6.4): bottom nav on
 * phone, navigation rail on tablet, sider on desktop. The role picks the items and the banner copy.
 */
export const AdminLayout = ({ role }: { role: StaffRole }) => {
  const { t } = useTranslation();
  const mainRef = useRouteEnter<HTMLElement>();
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
    document.title = `${title} · SYNO`;
  }, [title]);

  // Any navigation (a tile, back, a link elsewhere) leaves the More sheet closed
  useEffect(() => setMoreOpen(false), [pathname]);

  const counts = useNavCounts(role);
  const badgeFor = (to: string) => counts[to];

  const navEntries = primary.map((item) => {
    const badge = badgeFor(item.to);
    return {
      to: item.to,
      label: t(item.shortKey ?? item.labelKey),
      icon: item.icon,
      active: isActive(item, pathname, home),
      badge: badge?.count,
      badgeLabel: badge ? t(badge.labelKey, { count: badge.count }) : undefined,
    };
  });
  const more = {
    label: t('nav.more'),
    icon: <EllipsisOutlined />,
    onOpen: () => setMoreOpen(true),
    expanded: moreOpen,
  };

  // GRACE banner copy per role (6.4); Platform Admins are never subject to gym checks
  const graceEnd = useGraceEndDate(role === 'GYM_OWNER' && gymStatus === 'GRACE');
  const graceCopy =
    gymStatus !== 'GRACE' || role === 'PLATFORM_ADMIN'
      ? null
      : role === 'BRANCH_ADMIN'
        ? t('grace.branchAdmin')
        : graceEnd
          ? t('grace.ownerUntil', { date: formatDay(graceEnd) })
          : t('grace.owner');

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
            {
              key: item.to,
              icon: item.icon,
              label: (
                <Link to={item.to} className="pp-sider__link">
                  {t(item.labelKey)}
                  {!!badgeFor(item.to)?.count && (
                    <Badge
                      count={badgeFor(item.to)!.count}
                      className="pp-sider__badge"
                      aria-label={t(badgeFor(item.to)!.labelKey, { count: badgeFor(item.to)!.count })}
                    />
                  )}
                </Link>
              ),
            },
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
          {/* Every screen that is not a tab has a way back (D63) */}
          {back || !primary.some((item) => isActive(item, pathname, home)) ? (
            <TopbarBack to={back} home={home} />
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

        <main id="main" className="pp-shell__main" tabIndex={-1} ref={mainRef}>
          <Outlet />
        </main>
      </div>

      <BottomNav items={navEntries} more={more} />

      <MoreSheet
        open={moreOpen}
        onClose={() => setMoreOpen(false)}
        title={t('nav.more')}
        groups={NAV_GROUPS.map((key) => ({ key, label: t(`nav.groups.${key}`) }))}
        items={overflow.map((item) => {
          const badge = badgeFor(item.to);
          return {
            to: item.to,
            label: t(item.labelKey),
            description: item.descKey ? t(item.descKey) : undefined,
            icon: item.icon,
            group: item.group ?? 'operations',
            active: isActive(item, pathname, home),
            badge: badge?.count,
            badgeLabel: badge ? t(badge.labelKey, { count: badge.count }) : undefined,
          };
        })}
        footer={
          <button
            type="button"
            className="pp-sheet-row pp-pressable"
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
        }
      />
      <AccountSheet open={accountOpen} onClose={() => setAccountOpen(false)} />
    </div>
  );
};

type NavCount = { count: number; labelKey: string };

/**
 * Count badges on Approvals/Requests and Renewals (Design.md 6.2, 6.4), from the dashboard each role
 * already has. Refreshed every minute while the page is visible.
 */
const useNavCounts = (role: StaffRole): Record<string, NavCount | undefined> => {
  const platform = role === 'PLATFORM_ADMIN';
  const { data } = useQuery({
    queryKey: ['nav-counts', role],
    queryFn: async () => {
      if (platform) {
        const d = await http.get<Schemas['PlatformDashboardDto']>('/platform/dashboard');
        return { requests: d.pendingRequests ?? 0, renewals: d.renewalsDueIn15Days ?? 0 };
      }
      const d = await http.get<Schemas['ManageDashboardDto']>('/manage/dashboard');
      return { requests: d.pendingApprovals ?? 0, renewals: d.renewalsDueThisWeek ?? 0 };
    },
    staleTime: 60_000,
    refetchInterval: 60_000,
    refetchIntervalInBackground: false,
  });
  if (!data) return {};
  const home = homeFor(role);
  return platform
    ? {
        [`${home}/gym-requests`]: { count: data.requests, labelKey: 'nav.badgeRequests' },
        [`${home}/renewals`]: { count: data.renewals, labelKey: 'nav.badgeRenewals' },
      }
    : {
        [`${home}/approvals`]: { count: data.requests, labelKey: 'nav.badgeApprovals' },
        [`${home}/renewals`]: { count: data.renewals, labelKey: 'nav.badgeRenewals' },
      };
};

/** The owner banner names the date service continues until, when the subscription says so. */
const useGraceEndDate = (enabled: boolean) =>
  useQuery({
    queryKey: ['owner', 'subscription'],
    queryFn: () => http.get<Schemas['OwnerSubscriptionDto']>('/owner/subscription'),
    enabled,
    staleTime: 5 * 60_000,
  }).data?.current?.graceEndDate;
