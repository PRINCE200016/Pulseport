import { lazy, Suspense, type ReactNode } from 'react';
import { createBrowserRouter, type RouteObject } from 'react-router-dom';
import { PublicLayout } from '../layouts/PublicLayout';
import { SplashScreen } from '../components/WakingUpScreen';
import { RoleGuard } from './RoleGuard';
import { ErrorResult } from '../components/ErrorResult';
import { ScreenPlaceholder } from '../features/ScreenPlaceholder';
import { InactivePage, PendingPage, RejectedPage, UnavailablePage } from '../features/status/StatusPages';

type Milestone = 'F2' | 'F3' | 'F4';

// Each area is its own chunk: a member's phone never downloads the admin shells (Design.md 10)
const AdminLayout = lazy(() => import('../layouts/AdminLayout').then((m) => ({ default: m.AdminLayout })));
const MemberLayout = lazy(() => import('../layouts/MemberLayout').then((m) => ({ default: m.MemberLayout })));
const Area = ({ children }: { children: ReactNode }) => <Suspense fallback={<SplashScreen />}>{children}</Suspense>;

/** Routes of the navigation map (Design.md 8.0) whose screens a later milestone builds. */
const planned = (milestone: Milestone, paths: string[]): RouteObject[] =>
  paths.map((path) =>
    path === '' ? { index: true, element: <ScreenPlaceholder milestone={milestone} /> } : { path, element: <ScreenPlaceholder milestone={milestone} /> },
  );

const staffShared = ['approvals', 'approvals/:memberId/approve', 'members', 'members/:id', 'members/:id/renew', 'members/:id/edit', 'renewals', 'import'];

export const routes: RouteObject[] = [
  {
    element: <PublicLayout wide />,
    children: planned('F2', ['/']),
  },
  {
    element: <PublicLayout />,
    children: [
      ...planned('F2', ['/login', '/forgot-password', '/set-password', '/change-password', '/register-gym/:token']),
      ...planned('F4', ['/join/:branchQrToken']),
      { path: '/pending', element: <PendingPage /> },
      { path: '/rejected', element: <RejectedPage /> },
      { path: '/inactive', element: <InactivePage /> },
      { path: '/unavailable', element: <UnavailablePage /> },
    ],
  },
  {
    path: '/platform',
    element: (
      <RoleGuard roles={['PLATFORM_ADMIN']}>
        <Area>
          <AdminLayout role="PLATFORM_ADMIN" />
        </Area>
      </RoleGuard>
    ),
    children: [
      ...planned('F2', ['', 'gym-requests', 'gym-requests/:gymId', 'gyms', 'gyms/:gymId', 'gyms/:gymId/renew', 'renewals',
        'plans', 'plans/new', 'plans/:id', 'workout-types', 'workout-types/new', 'workout-types/:id', 'audit-log', 'settings',
        'notifications', 'account/password']),
      { path: '*', element: <ErrorResult code={404} home="/platform" /> },
    ],
  },
  {
    path: '/owner',
    element: (
      <RoleGuard roles={['GYM_OWNER']}>
        <Area>
          <AdminLayout role="GYM_OWNER" />
        </Area>
      </RoleGuard>
    ),
    children: [
      ...planned('F3', ['', ...staffShared, 'branches', 'branches/new', 'branches/:id', 'branch-admins', 'branch-admins/new',
        'branch-admins/:id', 'plans', 'plans/new', 'plans/:id', 'gym', 'subscription', 'notifications', 'account/password']),
      { path: '*', element: <ErrorResult code={404} home="/owner" /> },
    ],
  },
  {
    path: '/branch',
    element: (
      <RoleGuard roles={['BRANCH_ADMIN']}>
        <Area>
          <AdminLayout role="BRANCH_ADMIN" />
        </Area>
      </RoleGuard>
    ),
    children: [
      ...planned('F3', ['', ...staffShared, 'qr', 'notifications', 'account/password']),
      { path: '*', element: <ErrorResult code={404} home="/branch" /> },
    ],
  },
  {
    path: '/app',
    element: (
      <RoleGuard roles={['MEMBER']}>
        <Area>
          <MemberLayout />
        </Area>
      </RoleGuard>
    ),
    children: [
      ...planned('F4', ['', 'log', 'buddy', 'progress', 'me', 'me/edit', 'me/goals', 'me/membership', 'me/settings',
        'me/password', 'notifications']),
      { path: '*', element: <ErrorResult code={404} home="/app" /> },
    ],
  },
  {
    element: <PublicLayout />,
    children: [{ path: '*', element: <ErrorResult code={404} /> }],
  },
];

export const router = createBrowserRouter(routes);
