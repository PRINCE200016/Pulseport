import { describe, expect, it, vi } from 'vitest';
import { configure, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import '../../i18n/strings/admin';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { platformRoutes } from './routes';
import { deletionActions } from './DeletionZone';

configure({ asyncUtilTimeout: 10000 });
// Typing into dialogs is slow on a busy machine; the default 5 s is too tight for these flows
vi.setConfig({ testTimeout: 45_000 });

type Reply = { status?: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;

const useServer = (handler: Handler) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply = handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: 'Not found' } };
    const status = reply.status ?? 200;
    const data = status < 400 ? { success: true, data: reply.data } : reply.data;
    const response = { status, data, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const renderGym = () => {
  signIn('PLATFORM_ADMIN');
  const router = createMemoryRouter([{ path: '/platform', children: platformRoutes }], { initialEntries: ['/platform/gyms/7'] });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
};

const gym = (status: string, extra: Record<string, unknown> = {}) => ({
  id: 7,
  gymCode: 'GYM0007',
  name: 'Iron Temple Fitness',
  ownerName: 'Rahul Sharma',
  email: 'rahul.sharma@irontemple.in',
  phone: '9876543210',
  timezone: 'Asia/Kolkata',
  status,
  createdAt: '2026-09-28T06:12:45Z',
  approvedAt: '2026-10-01T05:00:00Z',
  branches: [],
  usage: { activeBranches: 1, maxBranches: 2, activeMembers: 10, maxMembers: 100 },
  ...extra,
});

const zone = async () => (await screen.findByRole('heading', { name: 'Data and deletion' })).closest('section')!;
const calls = (adapter: ReturnType<typeof useServer>, url: string) => adapter.mock.calls.filter(([c]) => c.url === url).map(([c]) => c);

describe('deletionActions', () => {
  it('follows the transition table: schedule from BLOCKED, cancel and delete from DELETION_SCHEDULED, no export once DELETED', () => {
    expect(deletionActions('ACTIVE')).toEqual({ exportData: true, schedule: false, cancel: false, delete: false });
    expect(deletionActions('BLOCKED')).toEqual({ exportData: true, schedule: true, cancel: false, delete: false });
    expect(deletionActions('DELETION_SCHEDULED')).toEqual({ exportData: true, schedule: false, cancel: true, delete: true });
    expect(deletionActions('DELETED')).toEqual({ exportData: false, schedule: false, cancel: false, delete: false });
  });
});

describe('gym detail: data and deletion', () => {
  it('an active gym can only be exported', async () => {
    useServer((c) => (c.url === '/platform/gyms/7' ? { data: gym('ACTIVE') } : undefined));
    renderGym();

    const section = await zone();
    expect(within(section).getByRole('button', { name: /Download ZIP/ })).toBeInTheDocument();
    expect(within(section).queryByRole('button', { name: 'Schedule deletion' })).not.toBeInTheDocument();
    expect(within(section).queryByRole('button', { name: 'Delete permanently' })).not.toBeInTheDocument();
  });

  it('schedules the deletion of a blocked gym after a confirmation that names the retention period', async () => {
    const user = userEvent.setup();
    const adapter = useServer((c) => {
      if (c.url === '/platform/gyms/7') return { data: gym('BLOCKED') };
      if (c.url === '/platform/settings') return { data: { gracePeriodDays: 7, deletionRetentionDays: 90, chatRetentionDays: 30 } };
      if (c.url === '/platform/gyms/7/schedule-deletion') return { data: { id: 7, status: 'DELETION_SCHEDULED' } };
      return undefined;
    });
    renderGym();

    await user.click(within(await zone()).getByRole('button', { name: 'Schedule deletion' }));
    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByText('All its data is deleted after 90 days.')).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Schedule deletion' }));

    await waitFor(() => expect(calls(adapter, '/platform/gyms/7/schedule-deletion')).toHaveLength(1));
    expect(calls(adapter, '/platform/gyms/7/schedule-deletion')[0]!.method).toBe('patch');
  });

  it('a scheduled gym shows the due date; Delete permanently needs the exact name and sends it', async () => {
    const user = userEvent.setup();
    const adapter = useServer((c) => {
      if (c.url === '/platform/gyms/7' && c.method === 'get')
        return { data: gym('DELETION_SCHEDULED', { deletionScheduledAt: '2026-10-14T05:00:00Z', deletionDueAt: '2027-01-12T05:00:00Z' }) };
      if (c.url === '/platform/gyms/7' && c.method === 'delete') return { data: { id: 7, status: 'DELETED', rowsDeleted: {} } };
      return undefined;
    });
    renderGym();

    expect(await screen.findByText(/This gym's data will be deleted on/)).toBeInTheDocument();
    const section = await zone();
    expect(within(section).getByRole('button', { name: 'Cancel deletion' })).toBeInTheDocument();
    await user.click(within(section).getByRole('button', { name: 'Delete permanently' }));

    const dialog = await screen.findByRole('dialog');
    const confirm = within(dialog).getByRole('button', { name: 'Delete permanently' });
    expect(confirm).toBeDisabled();
    const input = within(dialog).getByRole('textbox');
    await user.type(input, 'iron temple fitness');
    expect(confirm).toBeDisabled();
    await user.clear(input);
    await user.type(input, 'Iron Temple Fitness');
    expect(confirm).toBeEnabled();
    await user.click(confirm);

    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.method === 'delete')).toBe(true));
    const call = adapter.mock.calls.find(([c]) => c.method === 'delete')![0];
    expect(call.url).toBe('/platform/gyms/7');
    expect(JSON.parse(call.data as string)).toEqual({ confirmName: 'Iron Temple Fitness' });
  });

  it('cancels a scheduled deletion with an optional note', async () => {
    const user = userEvent.setup();
    const adapter = useServer((c) => {
      if (c.url === '/platform/gyms/7') return { data: gym('DELETION_SCHEDULED') };
      if (c.url === '/platform/gyms/7/cancel-deletion') return { data: { id: 7, status: 'BLOCKED' } };
      return undefined;
    });
    renderGym();

    await user.click(within(await zone()).getByRole('button', { name: 'Cancel deletion' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByRole('textbox'), { target: { value: 'Owner paid' } });
    await user.click(within(dialog).getByRole('button', { name: 'Cancel deletion' }));

    await waitFor(() => expect(calls(adapter, '/platform/gyms/7/cancel-deletion')).toHaveLength(1));
    expect(JSON.parse(calls(adapter, '/platform/gyms/7/cancel-deletion')[0]!.data as string)).toEqual({ note: 'Owner paid' });
  });

  it('a deleted gym shows only its tombstone: banner, no tabs, no actions', async () => {
    useServer((c) => (c.url === '/platform/gyms/7' ? { data: gym('DELETED', { deletedAt: '2026-10-14T05:00:00Z' }) } : undefined));
    renderGym();

    expect(await screen.findByText(/Only this record and the audit log remain/)).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Data and deletion' })).not.toBeInTheDocument();
    expect(screen.queryByRole('radiogroup', { name: 'Gym sections' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Record renewal' })).not.toBeInTheDocument();
  });
});
