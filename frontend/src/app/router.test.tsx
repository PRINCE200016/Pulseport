import { describe, it, expect, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter, Routes, Route, Navigate, Outlet } from 'react-router-dom';
import React from 'react';
import { useAuthStore, UserRole } from '../store/authStore';

// Inline the ProtectedRoute logic so we don't import the full router
// (which pulls in createBrowserRouter and lazy-loads all pages)
const ProtectedRouteInline: React.FC<{ allowedRoles: UserRole[] }> = ({ allowedRoles }) => {
  const { isAuthenticated, user } = useAuthStore();
  if (!isAuthenticated || !user) return <Navigate to="/login" replace />;
  if (!allowedRoles.includes(user.role)) return <Navigate to="/access-denied" replace />;
  return <Outlet />;
};

describe('Route Guards (ProtectedRoute)', () => {
  beforeEach(() => {
    useAuthStore.getState().logout();
  });

  it('redirects unauthenticated user to /login', () => {
    render(
      <MemoryRouter initialEntries={['/platform']}>
        <Routes>
          <Route path="/login" element={<div>Login Page</div>} />
          <Route element={<ProtectedRouteInline allowedRoles={['PLATFORM_ADMIN']} />}>
            <Route path="/platform" element={<div>Platform Secret Content</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('Login Page')).toBeInTheDocument();
    expect(screen.queryByText('Platform Secret Content')).not.toBeInTheDocument();
  });

  it('redirects authenticated user without required role to /access-denied', () => {
    useAuthStore.getState().setAuth(
      { id: 2, role: 'MEMBER', email: 'member@example.com', fullName: 'Test Member' },
      'test_token'
    );

    render(
      <MemoryRouter initialEntries={['/platform']}>
        <Routes>
          <Route path="/access-denied" element={<div>Access Denied Page</div>} />
          <Route element={<ProtectedRouteInline allowedRoles={['PLATFORM_ADMIN']} />}>
            <Route path="/platform" element={<div>Platform Secret Content</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('Access Denied Page')).toBeInTheDocument();
    expect(screen.queryByText('Platform Secret Content')).not.toBeInTheDocument();
  });

  it('allows access to user with authorized role', () => {
    useAuthStore.getState().setAuth(
      { id: 1, role: 'PLATFORM_ADMIN', email: 'admin@pulseport.com', fullName: 'Admin User' },
      'admin_token'
    );

    render(
      <MemoryRouter initialEntries={['/platform']}>
        <Routes>
          <Route path="/access-denied" element={<div>Access Denied Page</div>} />
          <Route element={<ProtectedRouteInline allowedRoles={['PLATFORM_ADMIN']} />}>
            <Route path="/platform" element={<div>Platform Secret Content</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('Platform Secret Content')).toBeInTheDocument();
  });

  it('GYM_OWNER cannot access PLATFORM_ADMIN route', () => {
    useAuthStore.getState().setAuth(
      { id: 3, role: 'GYM_OWNER', email: 'owner@gym.com', fullName: 'Gym Owner' },
      'owner_token'
    );

    render(
      <MemoryRouter initialEntries={['/platform']}>
        <Routes>
          <Route path="/access-denied" element={<div>Access Denied Page</div>} />
          <Route element={<ProtectedRouteInline allowedRoles={['PLATFORM_ADMIN']} />}>
            <Route path="/platform" element={<div>Platform Secret Content</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    );

    expect(screen.getByText('Access Denied Page')).toBeInTheDocument();
    expect(screen.queryByText('Platform Secret Content')).not.toBeInTheDocument();
  });
});
