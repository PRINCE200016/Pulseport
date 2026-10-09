import React from 'react';
import { createBrowserRouter, Navigate, Outlet } from 'react-router-dom';
import { useAuthStore, UserRole } from '../store/authStore';

// Layouts
import { PublicLayout } from '../layouts/PublicLayout';
import { AdminLayout } from '../layouts/AdminLayout';
import { MemberLayout } from '../layouts/MemberLayout';

// Public Pages
import { LandingPage } from '../features/registration/LandingPage';
import { LoginPage } from '../features/auth/LoginPage';
import { ForgotPasswordPage } from '../features/auth/ForgotPasswordPage';
import {
  GymRegistrationPage,
  MemberRegistrationPage,
} from '../features/registration/RegistrationPages';
import { ApprovalPendingPage } from '../features/auth/ApprovalPendingPage';
import { ServiceUnavailablePage } from '../features/auth/ServiceUnavailablePage';
import { AccessDeniedPage } from '../features/auth/AccessDeniedPage';

// Admin & Member Pages
import { PlatformDashboardPage } from '../features/platform/PlatformDashboardPage';
import { OwnerDashboardPage, OwnerSubscriptionPage } from '../features/owner/OwnerPages';
import { BranchDashboardPage } from '../features/branch/BranchDashboardPage';
import {
  MemberHomePage,
  MemberLogPage,
  MemberBuddyPage,
  MemberProgressPage,
  MemberProfilePage,
} from '../features/member/MemberPages';

// Role Guard Component
export interface ProtectedRouteProps {
  allowedRoles: UserRole[];
}

export const ProtectedRoute: React.FC<ProtectedRouteProps> = ({ allowedRoles }) => {
  const { isAuthenticated, user } = useAuthStore();

  if (!isAuthenticated || !user) {
    return <Navigate to="/login" replace />;
  }

  if (!allowedRoles.includes(user.role)) {
    return <Navigate to="/access-denied" replace />;
  }

  return <Outlet />;
};

export const router = createBrowserRouter([
  // Public Routes
  {
    element: <PublicLayout />,
    children: [
      { path: '/', element: <LandingPage /> },
      { path: '/login', element: <LoginPage /> },
      { path: '/forgot-password', element: <ForgotPasswordPage /> },
      { path: '/register-gym/:token', element: <GymRegistrationPage /> },
      { path: '/join/:branchQrToken', element: <MemberRegistrationPage /> },
      { path: '/pending', element: <ApprovalPendingPage /> },
      { path: '/unavailable', element: <ServiceUnavailablePage /> },
      { path: '/access-denied', element: <AccessDeniedPage /> },
    ],
  },

  // Platform Admin Area
  {
    path: '/platform',
    element: <ProtectedRoute allowedRoles={['PLATFORM_ADMIN']} />,
    children: [
      {
        element: <AdminLayout />,
        children: [
          { index: true, element: <Navigate to="/platform/dashboard" replace /> },
          { path: 'dashboard', element: <PlatformDashboardPage /> },
          { path: 'gyms', element: <PlatformDashboardPage /> },
          { path: 'plans', element: <PlatformDashboardPage /> },
          { path: 'settings', element: <PlatformDashboardPage /> },
          { path: 'audit', element: <PlatformDashboardPage /> },
        ],
      },
    ],
  },

  // Gym Owner Area
  {
    path: '/owner',
    element: <ProtectedRoute allowedRoles={['GYM_OWNER']} />,
    children: [
      {
        element: <AdminLayout />,
        children: [
          { index: true, element: <Navigate to="/owner/dashboard" replace /> },
          { path: 'dashboard', element: <OwnerDashboardPage /> },
          { path: 'branches', element: <OwnerDashboardPage /> },
          { path: 'members', element: <OwnerDashboardPage /> },
          { path: 'plans', element: <OwnerDashboardPage /> },
          { path: 'subscription', element: <OwnerSubscriptionPage /> },
          { path: 'reports', element: <OwnerDashboardPage /> },
        ],
      },
    ],
  },

  // Branch Admin Area
  {
    path: '/branch',
    element: <ProtectedRoute allowedRoles={['BRANCH_ADMIN']} />,
    children: [
      {
        element: <AdminLayout />,
        children: [
          { index: true, element: <Navigate to="/branch/dashboard" replace /> },
          { path: 'dashboard', element: <BranchDashboardPage /> },
          { path: 'members', element: <BranchDashboardPage /> },
          { path: 'renewals', element: <BranchDashboardPage /> },
          { path: 'announcements', element: <BranchDashboardPage /> },
        ],
      },
    ],
  },

  // Member Area (Mobile-First Bottom Tabs)
  {
    path: '/app',
    element: <ProtectedRoute allowedRoles={['MEMBER']} />,
    children: [
      {
        element: <MemberLayout />,
        children: [
          { index: true, element: <Navigate to="/app/home" replace /> },
          { path: 'home', element: <MemberHomePage /> },
          { path: 'log', element: <MemberLogPage /> },
          { path: 'buddy', element: <MemberBuddyPage /> },
          { path: 'progress', element: <MemberProgressPage /> },
          { path: 'profile', element: <MemberProfilePage /> },
        ],
      },
    ],
  },

  // Fallback 404
  {
    path: '*',
    element: <Navigate to="/" replace />,
  },
]);
