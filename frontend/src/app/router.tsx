import { lazy, Suspense, type ReactNode } from 'react';
import { createBrowserRouter, type RouteObject } from 'react-router-dom';
import { PublicLayout } from '../layouts/PublicLayout';
import { SplashScreen } from '../components/WakingUpScreen';
import { RoleGuard } from './RoleGuard';
import { ErrorResult } from '../components/ErrorResult';
import { RouteError } from '../components/RouteError';
import { InactivePage, PendingPage, RejectedPage, UnavailablePage } from '../features/status/StatusPages';
import { landingRoutes, publicRoutes } from '../features/public/routes';
import { platformRoutes } from '../features/platform/routes';
import { ownerRoutes } from '../features/owner/routes';
import { staffRoutes } from '../features/staff/routes';
import { joinRoutes, memberRoutes } from '../features/member/routes';
import { memberAppRoutes } from '../features/memberApp/routes';
import { isAppUi } from '../features/memberApp/game';
import { accountRoutes } from '../features/account/routes';

// Each area is its own chunk: a member's phone never downloads the admin shells (Design.md 10)
const AdminLayout = lazy(() => import('../layouts/AdminLayout').then((m) => ({ default: m.AdminLayout })));
const MemberLayout = lazy(() => import('../layouts/MemberLayout').then((m) => ({ default: m.MemberLayout })));
const MemberAppLayout = lazy(() => import('../features/memberApp/MemberAppLayout').then((m) => ({ default: m.MemberAppLayout })));
// The member app UI (v3) is for the Android app only; the website keeps the classic member screens
const appUi = isAppUi();
const Area = ({ children }: { children: ReactNode }) => <Suspense fallback={<SplashScreen />}>{children}</Suspense>;

/** Route tree of the navigation map (Design.md 8.0). Feature folders own their routes. */
export const routes: RouteObject[] = [
  { element: <PublicLayout wide />, children: landingRoutes },
  {
    element: <PublicLayout />,
    children: [
      ...publicRoutes,
      ...joinRoutes,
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
    children: [...platformRoutes, ...accountRoutes(), { path: '*', element: <ErrorResult code={404} home="/platform" /> }],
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
      ...staffRoutes('GYM_OWNER'),
      ...ownerRoutes,
      ...accountRoutes(),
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
    children: [...staffRoutes('BRANCH_ADMIN'), ...accountRoutes(), { path: '*', element: <ErrorResult code={404} home="/branch" /> }],
  },
  {
    path: '/app',
    element: (
      <RoleGuard roles={['MEMBER']}>
        <Area>
          {appUi ? <MemberAppLayout /> : <MemberLayout />}
        </Area>
      </RoleGuard>
    ),
    // Members change their password at /app/me/password; only notifications are shared
    children: [
      ...(appUi ? memberAppRoutes : memberRoutes),
      ...accountRoutes().filter((route) => route.path === 'notifications'),
      { path: '*', element: <ErrorResult code={404} home="/app" /> },
    ],
  },
  { element: <PublicLayout />, children: [{ path: '*', element: <ErrorResult code={404} /> }] },
];

// One root error screen: a crash on any screen shows Reload / Go home and copyable details, not React Router's developer page
export const router = createBrowserRouter([{ errorElement: <RouteError />, children: routes }]);
