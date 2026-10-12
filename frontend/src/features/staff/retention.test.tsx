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
const json = (config: InternalAxiosRequestConfig) => JSON.parse(config.data as string) as Record<string, unknown>;

const renderStaff = (role: 'GYM_OWNER' | 'BRANCH_ADMIN', path: string) => {
  signIn(role, { branchId: role === 'BRANCH_ADMIN' ? 11 : null, fullName: 'Priya Nair' });
  const base = role === 'GYM_OWNER' ? '/owner' : '/branch';
  const router = createMemoryRouter([{ path: base, children: staffRoutes(role) }], { initialEntries: [path] });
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

const LONG = { timeout: 15000 };
const BRANCHES = page([
  { id: 11, name: 'Kothrud', status: 'ACTIVE', attendanceEnabled: true },
  { id: 12, name: 'Baner', status: 'ACTIVE', attendanceEnabled: false },
]);

beforeAll(() => {
  MotionGlobalConfig.skipAnimations = true;
});
afterEach(() => vi.restoreAllMocks());

describe('announcements', () => {
  it('posts a gym-wide announcement from the owner sheet', async () => {
    let body: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/manage/announcements' && config.method === 'post') {
        body = json(config);
        return { status: 201, data: { id: 5, title: body.title, message: body.message, active: true } };
      }
      if (config.url === '/manage/announcements') return { data: page([]) };
      if (config.url === '/owner/branches') return { data: BRANCHES };
      return undefined;
    });
    const router = renderStaff('GYM_OWNER', '/owner/announcements/new');

    const sheet = await screen.findByRole('dialog', {}, LONG);
    fireEvent.change(within(sheet).getByLabelText('Title'), { target: { value: 'Diwali timings' } });
    fireEvent.change(within(sheet).getByLabelText('Message'), { target: { value: 'Open 6 am to 12 noon on 1 Nov.' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Post announcement' }));

    await waitFor(() => expect(body).toEqual({ title: 'Diwali timings', message: 'Open 6 am to 12 noon on 1 Nov.' }), LONG);
    await waitFor(() => expect(router.state.location.pathname).toBe('/owner/announcements'), LONG);
  });

  it('lets a branch admin delete only their branch announcements', async () => {
    let deleted = '';
    useServer((config) => {
      if (config.method === 'delete') {
        deleted = config.url ?? '';
        return { data: null };
      }
      if (config.url === '/manage/announcements')
        return {
          data: page([
            { id: 1, branchId: null, title: 'Gym closed Sunday', message: 'Maintenance.', active: true, expiresAt: '2026-11-01T00:00:00Z' },
            { id: 2, branchId: 11, title: 'New yoga batch', message: 'Starts Monday.', active: true, expiresAt: '2026-11-01T00:00:00Z' },
          ]),
        };
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/announcements');

    expect(await screen.findByText('Gym closed Sunday', {}, LONG)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Delete Gym closed Sunday' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Delete New yoga batch' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Delete announcement' }, LONG));
    await waitFor(() => expect(deleted).toBe('/manage/announcements/2'), LONG);
  });
});

describe('attendance desk', () => {
  it('checks a member in by code and out from the live list', async () => {
    let checkIn: Record<string, unknown> | null = null;
    let checkedOut = '';
    const visits: Record<string, unknown>[] = [];
    useServer((config) => {
      if (config.url === '/manage/attendance/check-in') {
        checkIn = json(config);
        const visit = { id: 90, memberId: 7, memberCode: 'GYM0001-M0007', memberName: 'Asha Rao', checkInAt: new Date().toISOString() };
        visits.push(visit);
        return { status: 201, data: visit };
      }
      if (config.url === '/manage/attendance/90/check-out') {
        checkedOut = config.method ?? '';
        visits[0]!.checkOutAt = new Date().toISOString();
        return { data: visits[0] };
      }
      if (config.url === '/manage/attendance') return { data: page([...visits]) };
      if (config.url === '/manage/members') return { data: page([]) };
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/attendance');

    const input = await screen.findByLabelText('Member code', {}, LONG);
    await waitFor(() => expect(input).toHaveFocus(), LONG);
    fireEvent.change(input, { target: { value: 'gym0001-m0007' } });
    fireEvent.click(screen.getByRole('button', { name: 'Check in' }));

    await waitFor(() => expect(checkIn).toEqual({ memberCode: 'GYM0001-M0007' }), LONG);
    fireEvent.click(await screen.findByRole('button', { name: 'Check out Asha Rao' }, LONG));
    await waitFor(() => expect(checkedOut).toBe('patch'), LONG);
    expect(await screen.findByText(/^In .* · Out /, {}, LONG)).toBeInTheDocument();
  });

  it('shows an unknown code under the input', async () => {
    useServer((config) => {
      if (config.url === '/manage/attendance/check-in') return { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: 'Member not found' } };
      if (config.url === '/manage/attendance') return { data: page([]) };
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/attendance');
    fireEvent.change(await screen.findByLabelText('Member code', {}, LONG), { target: { value: 'GYM0001-M0999' } });
    fireEvent.click(screen.getByRole('button', { name: 'Check in' }));
    expect(await screen.findByText('No active member with code GYM0001-M0999 at this branch.', {}, LONG)).toBeInTheDocument();
  });

  it('tells a branch admin when attendance is off', async () => {
    useServer((config) =>
      config.url === '/manage/attendance' ? { status: 403, data: { success: false, errorCode: 'FORBIDDEN', message: 'Attendance is off' } } : undefined,
    );
    renderStaff('BRANCH_ADMIN', '/branch/attendance');
    expect(await screen.findByText('Attendance is off', {}, LONG)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Check in' })).not.toBeInTheDocument();
  });

  it('sends the owner check-in to the attendance branch', async () => {
    let checkIn: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/owner/branches') return { data: BRANCHES };
      if (config.url === '/manage/attendance/check-in') {
        checkIn = json(config);
        return { status: 201, data: { id: 1, memberName: 'Asha Rao', checkInAt: new Date().toISOString() } };
      }
      if (config.url === '/manage/attendance') return { data: page([]) };
      return undefined;
    });
    renderStaff('GYM_OWNER', '/owner/attendance');
    fireEvent.change(await screen.findByLabelText('Member code', {}, LONG), { target: { value: 'GYM0001-M0007' } });
    fireEvent.click(screen.getByRole('button', { name: 'Check in' }));
    await waitFor(() => expect(checkIn).toEqual({ memberCode: 'GYM0001-M0007', branchId: 11 }), LONG);
  });
});

describe('inactive members', () => {
  it('lists inactive members with a call link', async () => {
    const adapter = useServer((config) =>
      config.url === '/manage/inactive-members'
        ? { data: page([{ id: 4, fullName: 'Vikram Singh', memberCode: 'GYM0001-M0004', phone: '9000000004', lastActiveDate: '2026-09-28', daysInactive: 14 }]) }
        : undefined,
    );
    renderStaff('BRANCH_ADMIN', '/branch/inactive?days=14');
    expect(await screen.findByText('Vikram Singh', {}, LONG)).toBeInTheDocument();
    expect(screen.getByText('14 days')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Call Vikram Singh' })).toHaveAttribute('href', 'tel:9000000004');
    expect(adapter.mock.calls.find(([c]) => c.url === '/manage/inactive-members')![0].params).toMatchObject({ days: '14' });
  });
});

describe('transfers', () => {
  const member = { id: 118, fullName: 'Rahul Sharma', memberCode: 'GYM0001-M0118', status: 'ACTIVE', branchId: 11, branchName: 'Kothrud', profile: {} };

  it('transfers a member and asks for a new plan when the old one stays behind', async () => {
    let body: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/manage/members/118') return { data: member };
      if (config.url === '/owner/branches') return { data: BRANCHES };
      if (config.url === '/owner/members/118/transfer') {
        body = json(config);
        return {
          data: {
            transfer: { id: 3, memberId: 118, fromBranchName: 'Kothrud', toBranchName: 'Baner' },
            currentPlanName: 'Kothrud Monthly',
            currentPlanAccessType: 'SINGLE_BRANCH',
            newPlanRequired: true,
          },
        };
      }
      if (config.url === '/manage/membership-plans') return { data: page([]) };
      return undefined;
    });
    const router = renderStaff('GYM_OWNER', '/owner/members/118');

    fireEvent.click(await screen.findByRole('button', { name: 'More actions' }, LONG));
    fireEvent.click(await screen.findByText('Transfer to another branch', {}, LONG));
    const dialog = await screen.findByRole('dialog', { name: 'Transfer Rahul Sharma' }, LONG);
    fireEvent.mouseDown(within(dialog).getByRole('combobox', { name: 'Move to branch' }));
    fireEvent.click(await screen.findByTitle('Baner', {}, LONG));
    fireEvent.change(within(dialog).getByLabelText('Reason'), { target: { value: 'Moved house' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Transfer member' }));

    await waitFor(() => expect(body).toEqual({ toBranchId: 12, reason: 'Moved house' }), LONG);
    expect(await screen.findByText(/covers only the old branch/, {}, LONG)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Assign plan now' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/owner/members/118/renew'), LONG);
  });

  it('hides transfer from a branch admin', async () => {
    useServer((config) => (config.url === '/manage/members/118' ? { data: member } : undefined));
    renderStaff('BRANCH_ADMIN', '/branch/members/118');
    fireEvent.click(await screen.findByRole('button', { name: 'More actions' }, LONG));
    expect(await screen.findByText('Edit', {}, LONG)).toBeInTheDocument();
    expect(screen.queryByText('Transfer to another branch')).not.toBeInTheDocument();
  });

  it('lists the owner transfer history', async () => {
    useServer((config) =>
      config.url === '/owner/transfers'
        ? { data: page([{ id: 3, memberId: 118, memberName: 'Rahul Sharma', fromBranchName: 'Kothrud', toBranchName: 'Baner', reason: 'Moved house', transferredAt: '2026-10-10T05:00:00Z' }]) }
        : config.url === '/owner/branches'
          ? { data: BRANCHES }
          : undefined,
    );
    renderStaff('GYM_OWNER', '/owner/transfers');
    expect(await screen.findByText('Kothrud → Baner', {}, LONG)).toBeInTheDocument();
    expect(screen.getByText(/Moved house/)).toBeInTheDocument();
  });
});
