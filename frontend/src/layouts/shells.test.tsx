import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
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
    ['GYM_OWNER', '/owner', ['Home', 'Approvals', 'Attendance', 'Renewals', 'More']],
    ['BRANCH_ADMIN', '/branch', ['Home', 'Approvals', 'Attendance', 'Renewals', 'More']],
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
    expect(screen.getByRole('status')).toHaveTextContent("This gym's SYNO subscription needs renewal");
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

  describe('More sheet', () => {
    const openMore = () => fireEvent.click(within(bottomNav()).getByRole('button', { name: 'More' }));
    const sheet = () => screen.getByRole('dialog', { name: 'More' });
    const closed = () => waitFor(() => expect(screen.queryByRole('dialog', { name: 'More' })).not.toBeInTheDocument());

    it('shows the owner overflow grouped, with a description per item and a search box, and locks the page (D63)', () => {
      signIn('GYM_OWNER');
      renderAt('/owner/reports', <Route path="/owner/*" element={<AdminLayout role="GYM_OWNER" />} />);
      openMore();
      expect(within(bottomNav()).getByRole('button', { name: 'More' })).toHaveAttribute('aria-expanded', 'true');
      const headings = within(sheet()).getAllByRole('heading', { level: 3 }).map((h) => h.textContent);
      expect(headings).toEqual(['People', 'Daily desk', 'Grow', 'Money and insights', 'Gym setup']);
      // Members stays the first People item even though Home has a search
      expect(within(sheet()).getAllByRole('link')[0]).toHaveTextContent(/^MembersFind, add and manage members$/);
      expect(within(sheet()).getByRole('link', { name: /^Reports/ })).toHaveAttribute('aria-current', 'page');
      expect(within(sheet()).queryByRole('link', { name: 'Approvals' })).not.toBeInTheDocument();
      expect(document.body.style.position).toBe('fixed');

      fireEvent.change(within(sheet()).getByRole('searchbox', { name: 'Search the menu…' }), { target: { value: 'branch' } });
      // Search matches labels and descriptions
      const labels = () => within(sheet()).getAllByRole('link').map((l) => l.querySelector('.pp-more__label')?.textContent);
      expect(labels()).toEqual(['Transfers', 'Branches', 'Branch admins']);
      fireEvent.change(within(sheet()).getByRole('searchbox'), { target: { value: 'zzz' } });
      expect(within(sheet()).getByRole('status')).toHaveTextContent('Nothing in the menu matches "zzz"');
    });

    it('has no search box when the menu is short', () => {
      signIn('PLATFORM_ADMIN');
      renderAt('/platform', <Route path="/platform/*" element={<AdminLayout role="PLATFORM_ADMIN" />} />);
      openMore();
      expect(within(sheet()).queryByRole('searchbox')).not.toBeInTheDocument();
      expect(within(sheet()).getByRole('link', { name: 'Audit log' })).toBeInTheDocument();
    });

    it('closes on the close button, Esc, the scrim and a chosen tile, and opens again each time', async () => {
      signIn('BRANCH_ADMIN');
      renderAt('/branch', <Route path="/branch/*" element={<AdminLayout role="BRANCH_ADMIN" />} />);

      openMore();
      fireEvent.click(within(sheet()).getByRole('button', { name: 'Close' }));
      await closed();
      expect(document.body.style.position).toBe('');

      openMore();
      fireEvent.keyDown(sheet(), { key: 'Escape' });
      await closed();

      openMore();
      fireEvent.click(screen.getByTestId('more-scrim'));
      await closed();

      openMore();
      fireEvent.click(within(sheet()).getByRole('link', { name: /^Classes/ }));
      await closed();
      expect(within(bottomNav()).getByRole('button', { name: 'More' })).toHaveAttribute('aria-expanded', 'false');

      openMore();
      expect(within(sheet()).getByRole('link', { name: /^Classes/ })).toHaveAttribute('aria-current', 'page');
    });
  });

  it('gives members five tabs with Log in the middle and no grace banner', () => {
    signIn('MEMBER');
    useAuthStore.getState().setGymStatus('GRACE');
    renderAt('/app/log', <Route path="/app/*" element={<MemberLayout />} />);
    const tabs = within(bottomNav()).getAllByRole('link');
    expect(tabs.map((tab) => tab.textContent)).toEqual(['Home', 'Log', 'Buddy', 'Progress', 'Me']);
    expect(tabs[1]).toHaveAttribute('aria-current', 'page');
    expect(document.querySelector('.pp-banner--warning')).toBeNull();
  });
});
