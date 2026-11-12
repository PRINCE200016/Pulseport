import { lazy, Suspense, type ComponentType, type LazyExoticComponent } from 'react';
import type { RouteObject } from 'react-router-dom';
import { PageSkeleton } from '../../components/ui/Page';

// Every member screen is its own chunk; Recharts loads only with Progress (Design.md 10)
const pages = {
  home: lazy(() => import('./pages/HomePage')),
  log: lazy(() => import('./pages/LogPage')),
  buddy: lazy(() => import('./pages/BuddyPage')),
  progress: lazy(() => import('./pages/ProgressPage')),
  me: lazy(() => import('./pages/MeHubPage')),
  edit: lazy(() => import('./pages/EditProfilePage')),
  goals: lazy(() => import('./pages/GoalsPage')),
  membership: lazy(() => import('./pages/MembershipPage')),
  settings: lazy(() => import('./pages/SettingsPage')),
  password: lazy(() => import('./pages/PasswordPage')),
  join: lazy(() => import('./pages/JoinPage')),
  badges: lazy(() => import('./pages/BadgesPage')),
  announcements: lazy(() => import('./pages/AnnouncementsPage')),
  attendance: lazy(() => import('./pages/AttendancePage')),
  data: lazy(() => import('./pages/DataPage')),
  checkIn: lazy(() => import('./pages/CheckInPage')),
  classes: lazy(() => import('./pages/ClassesPage')),
  plan: lazy(() => import('./pages/PlanPage')),
  invite: lazy(() => import('./pages/InvitePage')),
  setup: lazy(() => import('./setup/SetupPage')),
  reports: lazy(() => import('./reports/ReportsPage')),
  report: lazy(() => import('./reports/ReportsPage').then((m) => ({ default: m.ReportPage }))),
};

const page = (Page: LazyExoticComponent<ComponentType>, skeleton: 'memberHome' | 'form' | 'detail' = 'form') => (
  <Suspense fallback={<PageSkeleton variant={skeleton} />}>
    <Page />
  </Suspense>
);

/** /app/* children (Design.md 8.5) and the public join page. */
export const memberRoutes: RouteObject[] = [
  { index: true, element: page(pages.home, 'memberHome') },
  { path: 'log', element: page(pages.log) },
  { path: 'buddy', element: page(pages.buddy, 'detail') },
  { path: 'progress', element: page(pages.progress, 'detail') },
  { path: 'me', element: page(pages.me, 'detail') },
  { path: 'me/edit', element: page(pages.edit) },
  { path: 'me/goals', element: page(pages.goals) },
  { path: 'me/membership', element: page(pages.membership, 'detail') },
  { path: 'me/settings', element: page(pages.settings) },
  { path: 'me/password', element: page(pages.password) },
  { path: 'me/badges', element: page(pages.badges, 'detail') },
  { path: 'me/announcements', element: page(pages.announcements, 'detail') },
  { path: 'me/attendance', element: page(pages.attendance, 'detail') },
  { path: 'me/data', element: page(pages.data) },
  { path: 'check-in/:token', element: page(pages.checkIn, 'detail') },
  { path: 'classes', element: page(pages.classes, 'detail') },
  { path: 'plan', element: page(pages.plan, 'detail') },
  { path: 'me/invite', element: page(pages.invite, 'detail') },
  { path: 'setup', element: page(pages.setup) },
  { path: 'me/reports', element: page(pages.reports, 'detail') },
  { path: 'me/reports/:id', element: page(pages.report, 'detail') },
];
export const joinRoutes: RouteObject[] = [{ path: '/join/:branchQrToken', element: page(pages.join) }];
