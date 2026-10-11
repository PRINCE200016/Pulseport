import { beforeEach, describe, expect, it, vi } from 'vitest';
import { screen, within } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { AdminLayout } from './AdminLayout';
import { MemberLayout } from './MemberLayout';
import { useAuthStore } from '../store/authStore';
import { renderAt, signIn } from '../test/render';
import { apiClient } from '../api/axios';

const bottomNav = () => screen.getAllByRole('navigation', { name: 'Main navigation' }).find((n) => n.classList.contains('pp-bottomnav'))!;

describe('shells', () => {
  beforeEach(() => {
    useAuthStore.getState().logout();
    // The bell polls the unread count; answer it without a network
    apiClient.defaults.adapter = vi.fn(async (config) => ({ status: 200, statusText: '', headers: {}, config, data: { data: { count: 3 } } }));
  });

  it.each([
    ['PLATFORM_ADMIN', '/platform', ['Home', 'Requests', 'Gyms', 'Renewals', 'More']],
    ['GYM_OWNER', '/owner', ['Home', 'Approvals', 'Members', 'Renewals', 'More']],
    ['BRANCH_ADMIN', '/branch', ['Home', 'Approvals', 'Members', 'Renewals', 'More']],
  ] as const)('%s gets four destinations plus More on phone', (role, home, labels) => {
    signIn(role);
    renderAt(home, <Route path={`${home}/*`} element={<AdminLayout role={role} />} />);
    const items = Array.from(bottomNav().querySelectorAll('a, button'));
    expect(items.map((item) => item.textContent)).toEqual(labels);
    expect(within(bottomNav()).getByRole('link', { name: 'Home' })).toHaveAttribute('aria-current', 'page');
  });

  it('shows the grace banner with role copy to owners and branch admins only', () => {
    signIn('BRANCH_ADMIN');
    useAuthStore.getState().setGymStatus('GRACE');
    const { unmount } = renderAt('/branch', <Route path="/branch/*" element={<AdminLayout role="BRANCH_ADMIN" />} />);
    expect(screen.getByRole('status')).toHaveTextContent("This gym's PulsePort subscription needs renewal");
    unmount();

    signIn('PLATFORM_ADMIN');
    useAuthStore.getState().setGymStatus('GRACE');
    renderAt('/platform', <Route path="/platform/*" element={<AdminLayout role="PLATFORM_ADMIN" />} />);
    expect(screen.queryByText(/subscription/i, { selector: '.pp-banner *' })).not.toBeInTheDocument();
  });

  it('never shows the branch admin owner-only destinations', () => {
    signIn('BRANCH_ADMIN');
    renderAt('/branch', <Route path="/branch/*" element={<AdminLayout role="BRANCH_ADMIN" />} />);
    for (const label of ['Branches', 'Branch admins', 'Membership plans', 'Gym profile', 'My subscription']) {
      expect(screen.queryByRole('link', { name: label })).not.toBeInTheDocument();
    }
  });

  it('gives members five tabs with Log in the middle and no grace banner', () => {
    signIn('MEMBER');
    useAuthStore.getState().setGymStatus('GRACE');
    renderAt('/app/log', <Route path="/app/*" element={<MemberLayout />} />);
    const tabs = within(bottomNav()).getAllByRole('link');
    expect(tabs.map((tab) => tab.textContent)).toEqual(['Home', 'Log', 'Buddy', 'Progress', 'Profile']);
    expect(tabs[1]).toHaveAttribute('aria-current', 'page');
    expect(document.querySelector('.pp-banner--warning')).toBeNull();
  });
});
