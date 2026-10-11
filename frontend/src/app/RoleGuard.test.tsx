import { beforeEach, describe, expect, it } from 'vitest';
import { screen } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { RoleGuard } from './RoleGuard';
import { useAuthStore, safeNext } from '../store/authStore';
import { renderAt, signIn } from '../test/render';

const platformRoute = (
  <Route
    path="/platform"
    element={
      <RoleGuard roles={['PLATFORM_ADMIN']}>
        <div>Platform content</div>
      </RoleGuard>
    }
  />
);

describe('RoleGuard', () => {
  beforeEach(() => useAuthStore.getState().logout());

  it('sends a signed-out visitor to /login', () => {
    renderAt('/platform', platformRoute);
    expect(screen.getByText('Login screen')).toBeInTheDocument();
    expect(screen.queryByText('Platform content')).not.toBeInTheDocument();
  });

  it('shows a 403 result with a link to the user’s own home for another role', () => {
    signIn('MEMBER');
    renderAt('/platform', platformRoute);
    expect(screen.getByRole('heading', { name: "You don't have access to this page" })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Go to your home' })).toHaveAttribute('href', '/app');
    expect(screen.queryByText('Platform content')).not.toBeInTheDocument();
  });

  it('forces the password change before anything else', () => {
    signIn('PLATFORM_ADMIN');
    useAuthStore.getState().setMustChangePassword(true);
    renderAt('/platform', platformRoute);
    expect(screen.getByText('Change password screen')).toBeInTheDocument();
  });

  it('renders the area for its role', () => {
    signIn('PLATFORM_ADMIN');
    renderAt('/platform', platformRoute);
    expect(screen.getByText('Platform content')).toBeInTheDocument();
  });
});

describe('safeNext', () => {
  it('honours a next link only inside the user’s own area', () => {
    expect(safeNext('/owner/members?page=2', 'GYM_OWNER')).toBe('/owner/members?page=2');
    expect(safeNext('/owner', 'GYM_OWNER')).toBe('/owner');
    expect(safeNext('/platform/gyms', 'GYM_OWNER')).toBe('/owner');
    expect(safeNext('/ownerx', 'GYM_OWNER')).toBe('/owner');
    expect(safeNext('//evil.example.com', 'MEMBER')).toBe('/app');
    expect(safeNext('https://evil.example.com', 'MEMBER')).toBe('/app');
    expect(safeNext(null, 'BRANCH_ADMIN')).toBe('/branch');
  });
});
