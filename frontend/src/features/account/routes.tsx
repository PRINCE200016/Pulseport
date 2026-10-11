import { lazy, Suspense } from 'react';
import type { RouteObject } from 'react-router-dom';
import { PageSkeleton } from '../../components/ui/Page';

const NotificationsPage = lazy(() => import('./NotificationsPage').then((m) => ({ default: m.NotificationsPage })));
const AccountPasswordPage = lazy(() => import('./AccountPasswordPage').then((m) => ({ default: m.AccountPasswordPage })));

/** Shared by every signed-in role (Design.md 8.6): notifications and the voluntary password change. */
export const accountRoutes = (): RouteObject[] => [
  {
    path: 'notifications',
    element: (
      <Suspense fallback={<PageSkeleton variant="list" />}>
        <NotificationsPage />
      </Suspense>
    ),
  },
  {
    path: 'account/password',
    element: (
      <Suspense fallback={<PageSkeleton variant="form" />}>
        <AccountPasswordPage />
      </Suspense>
    ),
  },
];
