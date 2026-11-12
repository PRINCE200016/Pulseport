import { beforeEach, describe, expect, it } from 'vitest';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import { useAuthStore } from '../../store/authStore';
import { fail, ok, renderRoute, useServer } from '../public/testing';
import { destinationFor, NotificationsPage } from './NotificationsPage';

const notification = (id: number, type: string, read = false) => ({
  id,
  type,
  title: `Title ${id}`,
  message: 'Your membership at Iron Temple ends on 2026-10-14. Renew at the reception to keep going.',
  read,
  createdAt: new Date(Date.now() - 2 * 3600_000).toISOString(),
  readAt: null,
});

const page = (items: object[]) => ok({ items, page: 0, size: 20, totalItems: items.length, totalPages: 1 });

describe('NotificationsPage', () => {
  beforeEach(() => useAuthStore.getState().setAuth({ id: 3, fullName: 'Meera Iyer', role: 'BRANCH_ADMIN' }, 'jwt'));

  it('marks a notification read and opens its screen', async () => {
    const server = useServer((config) => {
      if (config.url === '/notifications') return page([notification(7001, 'NEW_REGISTRATION')]);
      if (config.url === '/notifications/unread-count') return ok({ count: 1 });
      return ok(notification(7001, 'NEW_REGISTRATION', true));
    });
    renderRoute('/branch/notifications', '/branch/notifications', <NotificationsPage />);
    fireEvent.click(await screen.findByRole('button', { name: /Title 7001/ }));
    expect(await screen.findByTestId('where')).toHaveTextContent('/branch/approvals');
    expect(server.mock.calls.some(([c]) => c.method === 'patch' && c.url === '/notifications/7001/read')).toBe(true);
  });

  it('titles bookings cancelled by a freeze in the app language (#5)', async () => {
    useServer((config) => {
      if (config.url === '/notifications') return page([notification(7002, 'CLASS_BOOKING_CANCELLED')]);
      if (config.url === '/notifications/unread-count') return ok({ count: 1 });
      return ok(notification(7002, 'CLASS_BOOKING_CANCELLED', true));
    });
    renderRoute('/branch/notifications', '/branch/notifications', <NotificationsPage />);
    expect(await screen.findByRole('button', { name: /Class bookings cancelled for your freeze/ }, { timeout: 15_000 })).toBeInTheDocument();
    expect(screen.queryByText('Title 7002')).not.toBeInTheDocument();
  });

  it('asks the API for unread only when the filter is in the URL', async () => {
    const server = useServer((config) => (config.url === '/notifications' ? page([]) : ok({ count: 0 })));
    renderRoute('/app/notifications?show=unread', '/app/notifications', <NotificationsPage />);
    expect(await screen.findByText('No unread notifications.')).toBeInTheDocument();
    const list = server.mock.calls.find(([c]) => c.url === '/notifications')![0];
    expect(list.params).toMatchObject({ unreadOnly: true, page: 0 });
    expect(screen.getByRole('button', { name: 'Mark all as read' })).toBeDisabled();
  });

  it('marks all as read', async () => {
    const server = useServer((config) => {
      if (config.url === '/notifications') return page([notification(1, 'MEMBERSHIP_EXPIRY')]);
      if (config.url === '/notifications/unread-count') return ok({ count: 1 });
      return ok({ updated: 1 });
    });
    renderRoute('/branch/notifications', '/branch/notifications', <NotificationsPage />);
    const button = await screen.findByRole('button', { name: 'Mark all as read' });
    await waitFor(() => expect(button).toBeEnabled());
    fireEvent.click(button);
    await waitFor(() => expect(server.mock.calls.some(([c]) => c.method === 'patch' && c.url === '/notifications/read-all')).toBe(true));
  });

  it('shows the error with its request id and a retry', async () => {
    useServer((config) => (config.url === '/notifications' ? fail(500, 'INTERNAL_ERROR') : ok({ count: 0 })));
    renderRoute('/owner/notifications', '/owner/notifications', <NotificationsPage />);
    expect(await screen.findByText('Ref: req123')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  });

  it('routes each type to the right screen per role', () => {
    expect(destinationFor('MEMBERSHIP_EXPIRY', 'GYM_OWNER')).toBe('/owner/renewals');
    expect(destinationFor('MEMBERSHIP_EXPIRY', 'MEMBER')).toBe('/app/me/membership');
    expect(destinationFor('GYM_STATUS_CHANGED', 'GYM_OWNER')).toBe('/owner/subscription');
    expect(destinationFor('NEW_REGISTRATION', 'MEMBER')).toBeNull();
    expect(destinationFor('GYM_APPROVED', 'PLATFORM_ADMIN')).toBeNull();
    expect(destinationFor('CLASS_BOOKING_CANCELLED', 'MEMBER')).toBe('/app/classes');
    // D97: a ready report opens itself from its refKey, else the list
    expect(destinationFor('REPORT_READY', 'MEMBER', 'REPORT:12')).toBe('/app/me/reports/12');
    expect(destinationFor('REPORT_READY', 'MEMBER')).toBe('/app/me/reports');
    expect(destinationFor('REPORT_READY', 'GYM_OWNER', 'REPORT:12')).toBeNull();
  });
});
