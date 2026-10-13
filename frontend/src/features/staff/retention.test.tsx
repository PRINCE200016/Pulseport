import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { MotionGlobalConfig } from 'motion/react';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { MotionProvider } from '../../components/motion/motion';
import { signIn } from '../../test/render';
import { staffRoutes } from './routes';
import { ownerRoutes } from '../owner/routes';

type Reply = { status?: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;

/** Fake backend: each handler answers or passes; unknown calls fail with 404. */
const useServer = (handler: Handler) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply = handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: `No mock for ${config.url}` } };
    const status = reply.status ?? 200;
    const body = status >= 400 ? reply.data : { success: true, data: reply.data };
    const response = { status, data: body, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const page = <T,>(items: T[]) => ({ items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 });
const LONG = { timeout: 20000 };
const body = (c: InternalAxiosRequestConfig) => JSON.parse(c.data as string) as Record<string, unknown>;

const renderStaff = (role: 'GYM_OWNER' | 'BRANCH_ADMIN', path: string) => {
  signIn(role, { branchId: role === 'BRANCH_ADMIN' ? 11 : null, fullName: 'Priya Nair' });
  const base = role === 'GYM_OWNER' ? '/owner' : '/branch';
  const children = role === 'GYM_OWNER' ? [...staffRoutes(role), ...ownerRoutes] : staffRoutes(role);
  const router = createMemoryRouter([{ path: base, children }], { initialEntries: [path] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <MotionProvider>
          <RouterProvider router={router} />
        </MotionProvider>
      </AntdApp>
    </QueryClientProvider>,
  );
  return router;
};

const branches = page([
  { id: 11, name: 'Kothrud', status: 'ACTIVE', attendanceEnabled: true },
  { id: 12, name: 'Baner', status: 'ACTIVE', attendanceEnabled: false },
]);

beforeAll(() => {
  MotionGlobalConfig.skipAnimations = true;
});
afterEach(() => vi.restoreAllMocks());

describe('inactive members', () => {
  const rows = page([{ id: 7, memberCode: 'GYM0007-M0042', fullName: 'Rahul Sharma', phone: '9876543210', branchId: 11, branchName: 'Kothrud', lastActiveDate: '2026-10-01', daysInactive: 10 }]);

  it('lists members with a call link and keeps the days filter in the URL; branch admins get no branch selector', async () => {
    const adapter = useServer((c) => (c.url === '/manage/inactive-members' ? { data: rows } : undefined));
    const router = renderStaff('BRANCH_ADMIN', '/branch/inactive-members?days=14');

    expect(await screen.findByText('Rahul Sharma', {}, LONG)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Call Rahul Sharma' })).toHaveAttribute('href', 'tel:9876543210');
    expect(screen.queryByLabelText('Branch')).not.toBeInTheDocument();
    expect(screen.queryByText(/Kothrud/)).not.toBeInTheDocument();
    expect(adapter.mock.calls.find(([c]) => c.url === '/manage/inactive-members')![0].params.days).toBe('14');

    fireEvent.click(screen.getByText('30 days'));
    await waitFor(() => expect(router.state.location.search).toBe('?days=30'));
    expect(adapter.mock.calls.some(([c]) => c.url === '/owner/branches')).toBe(false);
  });

  it('shows the owner a branch selector and the branch name', async () => {
    useServer((c) => (c.url === '/manage/inactive-members' ? { data: rows } : c.url === '/owner/branches' ? { data: branches } : undefined));
    renderStaff('GYM_OWNER', '/owner/inactive-members');
    expect(await screen.findByText('Rahul Sharma', {}, LONG)).toBeInTheDocument();
    expect(screen.getByLabelText('Branch')).toBeInTheDocument();
    expect(screen.getByText(/GYM0007-M0042 · Kothrud/)).toBeInTheDocument();
  });

  it('links the dashboard count to the list', async () => {
    useServer((c) => (c.url === '/manage/dashboard' ? { data: { activeMembers: 20, inactiveMembers: 4, activityTrend: [], branches: [] } } : c.url === '/manage/renewals-due' ? { data: page([]) } : undefined));
    renderStaff('BRANCH_ADMIN', '/branch');
    const tile = (await screen.findByText('Inactive 7+ days', {}, LONG)).closest('a')!;
    expect(tile).toHaveAttribute('href', '/branch/inactive-members');
    expect(within(tile).getByText('4')).toBeInTheDocument();
  });
});

describe('announcements', () => {
  const list = page([
    { id: 1, title: 'Diwali timings', message: 'Open 6-11 am on 1 Nov.', branchId: null, createdAt: '2026-10-10T05:00:00Z', expiresAt: '2026-11-09T05:00:00Z', active: true },
    { id: 2, title: 'New zumba batch', message: 'Mon, Wed, Fri 7 pm.', branchId: 11, createdAt: '2026-10-09T05:00:00Z', expiresAt: '2026-11-08T05:00:00Z', active: true },
  ]);

  it('lets the owner target one branch', async () => {
    let posted: Record<string, unknown> | null = null;
    useServer((c) => {
      if (c.url === '/manage/announcements' && c.method === 'post') {
        posted = body(c);
        return { status: 201, data: { id: 3 } };
      }
      if (c.url === '/manage/announcements') return { data: page([]) };
      if (c.url === '/owner/branches') return { data: branches };
      return undefined;
    });
    renderStaff('GYM_OWNER', '/owner/announcements/new');

    const sheet = await screen.findByRole('dialog', {}, LONG);
    fireEvent.change(within(sheet).getByLabelText(/Title/), { target: { value: 'Holiday on Sunday' } });
    fireEvent.change(within(sheet).getByLabelText(/Message/), { target: { value: 'The gym stays closed this Sunday.' } });
    fireEvent.mouseDown(within(sheet).getByRole('combobox', { name: /Send to/ }));
    fireEvent.click(await screen.findByTitle('Baner', {}, LONG));
    fireEvent.click(within(sheet).getByRole('button', { name: 'Post announcement' }));

    await waitFor(() => expect(posted).toEqual({ title: 'Holiday on Sunday', message: 'The gym stays closed this Sunday.', branchId: 12 }), LONG);
  });

  it('gives branch admins no target and never sends a branch', async () => {
    let posted: Record<string, unknown> | null = null;
    useServer((c) => {
      if (c.url === '/manage/announcements' && c.method === 'post') {
        posted = body(c);
        return { status: 201, data: { id: 3 } };
      }
      if (c.url === '/manage/announcements') return { data: page([]) };
      return undefined;
    });
    const router = renderStaff('BRANCH_ADMIN', '/branch/announcements/new');

    const sheet = await screen.findByRole('dialog', {}, LONG);
    expect(within(sheet).queryByRole('combobox', { name: /Send to/ })).not.toBeInTheDocument();
    fireEvent.change(within(sheet).getByLabelText(/Title/), { target: { value: 'Holiday on Sunday' } });
    fireEvent.change(within(sheet).getByLabelText(/Message/), { target: { value: 'Closed this Sunday.' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Post announcement' }));
    await waitFor(() => expect(posted).toEqual({ title: 'Holiday on Sunday', message: 'Closed this Sunday.' }), LONG);
    // A saved form is not "unsaved changes": the sheet closes without asking
    await waitFor(() => expect(router.state.location.pathname).toBe('/branch/announcements'), LONG);
    expect(screen.queryAllByText('Leave without saving?')).toHaveLength(0);
  });

  it('deletes only after confirming, and branch admins cannot delete gym-wide ones', async () => {
    const adapter = useServer((c) => {
      if (c.url === '/manage/announcements/2' && c.method === 'delete') return { data: null };
      if (c.url === '/manage/announcements') return { data: list };
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/announcements');

    const gymWide = (await screen.findByText('Diwali timings', {}, LONG)).closest('article')!;
    expect(within(gymWide).getByText(/All branches/)).toBeInTheDocument();
    expect(within(gymWide).queryByRole('button', { name: /Delete/ })).not.toBeInTheDocument();

    const own = screen.getByText('New zumba batch').closest('article')!;
    fireEvent.click(within(own).getByRole('button', { name: /Delete announcement/ }));
    const confirm = await screen.findByRole('dialog', {}, LONG);
    expect(within(confirm).getByText('Members will no longer see it in the app.')).toBeInTheDocument();
    expect(adapter.mock.calls.some(([c]) => c.method === 'delete')).toBe(false);
    fireEvent.click(within(confirm).getByRole('button', { name: 'Delete announcement' }));
    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.method === 'delete' && c.url === '/manage/announcements/2')).toBe(true), LONG);
  });
});

describe('attendance desk', () => {
  it('checks a member in by code, then out from today\'s list', async () => {
    let visits: unknown[] = [];
    const adapter = useServer((c) => {
      if (c.url === '/manage/attendance/check-in') {
        const v = { id: 5, memberId: 7, memberCode: 'GYM0007-M0042', memberName: 'Rahul Sharma', branchId: 11, checkInAt: new Date().toISOString(), checkOutAt: null };
        visits = [v];
        return { status: 201, data: v };
      }
      if (c.url === '/manage/attendance/5/check-out') {
        visits = [{ ...(visits[0] as object), checkOutAt: new Date().toISOString() }];
        return { data: visits[0] };
      }
      if (c.url === '/manage/attendance') return { data: page(visits) };
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/attendance');

    const input = await screen.findByLabelText('Member code', {}, LONG);
    await waitFor(() => expect(input).toHaveFocus());
    expect(screen.getByText('No one has checked in yet today.')).toBeInTheDocument();
    fireEvent.change(input, { target: { value: 'gym0007-m0042' } });
    fireEvent.click(screen.getByRole('button', { name: /Check in$/ }));

    const checkOut = await screen.findByRole('button', { name: 'Check out Rahul Sharma' }, LONG);
    const sent = adapter.mock.calls.find(([c]) => c.url === '/manage/attendance/check-in')![0];
    expect(body(sent)).toEqual({ memberCode: 'GYM0007-M0042' });
    expect(input).toHaveValue('');

    fireEvent.click(checkOut);
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Check out Rahul Sharma' })).not.toBeInTheDocument(), LONG);
    expect(adapter.mock.calls.some(([c]) => c.url === '/manage/attendance/5/check-out' && c.method === 'patch')).toBe(true);
  });

  it('shows the code error inline for an unknown member', async () => {
    useServer((c) => {
      if (c.url === '/manage/attendance/check-in') return { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: 'Member not found' } };
      if (c.url === '/manage/attendance') return { data: page([]) };
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/attendance');
    fireEvent.change(await screen.findByLabelText('Member code', {}, LONG), { target: { value: 'GYM0007-M9999' } });
    fireEvent.click(screen.getByRole('button', { name: /Check in$/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent('No member with this code in this branch.');
  });

  it('hides the desk when the branch flag is off', async () => {
    useServer((c) => (c.url === '/manage/attendance' ? { status: 403, data: { success: false, errorCode: 'FORBIDDEN', message: 'Attendance is off' } } : undefined));
    renderStaff('BRANCH_ADMIN', '/branch/attendance');
    expect(await screen.findByText('Attendance is off', {}, LONG)).toBeInTheDocument();
    expect(screen.queryByLabelText('Member code')).not.toBeInTheDocument();
  });

  it('sends the owner\'s chosen branch with the check-in and offers only branches with attendance on', async () => {
    const adapter = useServer((c) => {
      if (c.url === '/owner/branches') return { data: branches };
      if (c.url === '/manage/attendance') return { data: page([]) };
      if (c.url === '/manage/attendance/check-in') return { status: 201, data: { id: 1, memberName: 'Rahul Sharma' } };
      return undefined;
    });
    renderStaff('GYM_OWNER', '/owner/attendance');
    fireEvent.change(await screen.findByLabelText('Member code', {}, LONG), { target: { value: 'GYM0007-M0042' } });
    fireEvent.click(screen.getByRole('button', { name: /Check in$/ }));
    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/manage/attendance/check-in' && body(c).branchId === 11)).toBe(true), LONG);
    expect(adapter.mock.calls.find(([c]) => c.url === '/manage/attendance')![0].params.branchId).toBe('11');
    expect(screen.queryByText('Baner')).not.toBeInTheDocument();
  });
});

describe('branch transfer', () => {
  it('moves the member and asks for a new plan when the old one covers only the old branch', async () => {
    let sent: Record<string, unknown> | null = null;
    useServer((c) => {
      if (c.url === '/manage/members/118')
        return { data: { id: 118, fullName: 'Rahul Sharma', memberCode: 'GYM0007-M0042', status: 'ACTIVE', branchId: 11, branchName: 'Kothrud', profile: {} } };
      if (c.url === '/owner/branches') return { data: branches };
      if (c.url === '/owner/members/118/transfer') {
        sent = body(c);
        return {
          data: {
            transfer: { id: 1, memberId: 118, memberName: 'Rahul Sharma', fromBranchId: 11, fromBranchName: 'Kothrud', toBranchId: 12, toBranchName: 'Baner' },
            currentPlanName: 'Monthly',
            currentPlanAccessType: 'SINGLE_BRANCH',
            newPlanRequired: true,
          },
        };
      }
      return undefined;
    });
    renderStaff('GYM_OWNER', '/owner/members/118/transfer');

    const sheet = await screen.findByRole('dialog', {}, LONG);
    expect(await within(sheet).findByText('Transfer Rahul Sharma', {}, LONG)).toBeInTheDocument();
    fireEvent.mouseDown(await within(sheet).findByRole('combobox', { name: /New branch/ }, LONG));
    // the current branch is not offered
    expect(screen.queryByTitle('Kothrud')).not.toBeInTheDocument();
    fireEvent.click(await screen.findByTitle('Baner', {}, LONG));
    fireEvent.change(within(sheet).getByLabelText(/Reason/), { target: { value: 'Moved house to Baner' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Transfer member' }));

    expect(await screen.findByText("This member's plan covers only Kothrud. Record a new plan for Baner.", {}, LONG)).toBeInTheDocument();
    expect(sent).toEqual({ toBranchId: 12, reason: 'Moved house to Baner' });
    expect(screen.getByRole('link', { name: 'Renew membership' })).toHaveAttribute('href', '/owner/members/118/renew');
  });
});

describe('transfer history', () => {
  it('reads branch and member filters from the URL', async () => {
    const adapter = useServer((c) => {
      if (c.url === '/owner/branches') return { data: branches };
      if (c.url === '/owner/transfers')
        return {
          data: page([{ id: 1, memberId: 118, memberCode: 'GYM0007-M0042', memberName: 'Rahul Sharma', fromBranchName: 'Kothrud', toBranchName: 'Baner', reason: 'Moved', transferredAt: '2026-10-11T05:00:00Z' }]),
        };
      return undefined;
    });
    renderStaff('GYM_OWNER', '/owner/transfers?branchId=12&memberId=118');
    expect(await screen.findByText('Kothrud → Baner', {}, LONG)).toBeInTheDocument();
    expect(screen.getByText('Member: Rahul Sharma')).toBeInTheDocument();
    const params = adapter.mock.calls.find(([c]) => c.url === '/owner/transfers')![0].params;
    expect(params).toMatchObject({ branchId: '12', memberId: '118' });
  });
});
