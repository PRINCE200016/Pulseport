import { lazy, Suspense, type ReactNode } from 'react';
import type { RouteObject } from 'react-router-dom';
import { PageSkeleton } from '../../components/ui/Page';

const LandingPage = lazy(() => import('./LandingPage').then((m) => ({ default: m.LandingPage })));
const LoginPage = lazy(() => import('./LoginPage').then((m) => ({ default: m.LoginPage })));
const ForgotPasswordPage = lazy(() => import('./ForgotPasswordPage').then((m) => ({ default: m.ForgotPasswordPage })));
const SetPasswordPage = lazy(() => import('./SetPasswordPage').then((m) => ({ default: m.SetPasswordPage })));
const ForcedChangePasswordPage = lazy(() => import('./ChangePasswordForm').then((m) => ({ default: m.ForcedChangePasswordPage })));
const RegisterGymPage = lazy(() => import('./RegisterGymPage').then((m) => ({ default: m.RegisterGymPage })));
const TrialCheckInPage = lazy(() => import('./TrialCheckInPage').then((m) => ({ default: m.TrialCheckInPage })));

const page = (element: ReactNode) => <Suspense fallback={<PageSkeleton variant="form" />}>{element}</Suspense>;

/** Public pages in PublicLayout (Design.md 8.1). The landing page uses the wide layout. */
export const landingRoutes: RouteObject[] = [{ path: '/', element: page(<LandingPage />) }];
export const publicRoutes: RouteObject[] = [
  { path: '/login', element: page(<LoginPage />) },
  { path: '/forgot-password', element: page(<ForgotPasswordPage />) },
  { path: '/set-password', element: page(<SetPasswordPage />) },
  { path: '/change-password', element: page(<ForcedChangePasswordPage />) },
  { path: '/register-gym/:token', element: page(<RegisterGymPage />) },
  { path: '/check-in/:token/trial', element: page(<TrialCheckInPage />) },
];
