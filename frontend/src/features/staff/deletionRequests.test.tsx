import { beforeAll, describe, expect, it, vi } from 'vitest';
import { configure, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { MotionGlobalConfig } from 'motion/react';
import '../../i18n/i18n';
import '../../i18n/strings/admin';
import { apiClient } from '../../api/axios';
import { MotionProvider } from '../../components/motion/motion';
import { signIn } from '../../test/render';
import { destinationFor } from '../account/NotificationsPage';
import { staffRoutes } from './routes';

configure({ asyncUtilTimeout: 10000 });
// Typing into dialogs is slow on a busy machine; the default 5 s is too tight for these flows
vi.setConfig({ testTimeout: 45_000 });

type Reply = { status?: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;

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

const renderBranch = (path = '/branch/delete-requests') => {
  signIn('BRANCH_ADMIN', { branchId: 11, fullName: 'Priya Nair' });
  const router = createMemoryRouter([{ path: '/branch', children: staffRoutes('BRANCH_ADMIN') }], { initialEntries: [path] });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AntdApp>
        <MotionProvider>
          <RouterProvider router={router} />
        </MotionProvider>
      </AntdApp>
    </QueryClientProvider>,
  );
};

const pending = {
  id: 31,
  memberId: 501,
  memberCode: 'GYM0007-M0042',
  fullName: 'Anjali Deshmukh',
  branchId: 11,
  branchName: 'Kothrud',
  status: 'PENDING',
  reason: 'Moving to Mumbai',
  requestedAt: '2026-10-13T06:00:00Z',
};
const rejected = { ...pending, id: 30, fullName: 'Vikram Rao', status: 'REJECTED', processedAt: '2026-10-12T06:00:00Z', rejectionReason: 'Fees are due' };
const done = { ...pending, id: 29, fullName: 'Deleted member', status: 'DONE', reason: null, processedAt: '2026-10-11T06:00:00Z' };

beforeAll(async () => {
  MotionGlobalConfig.skipAnimations = true;
  await import('./DeletionRequestsPage');
}, 60000);

describe('deletion requests', () => {
  it('approving asks for confirmation with the consequences, then the card leaves', async () => {
    const user = userEvent.setup();
    let decided = false;
    const adapter = useServer((c) => {
      if (c.url === '/manage/delete-requests') return { data: page(decided ? [] : [pending]) };
      if (c.url === '/manage/delete-requests/31/approve') {
        decided = true;
        return { data: { id: 31, status: 'DONE' } };
      }
      return undefined;
    });
    renderBranch();

    const card = await screen.findByRole('article', { name: 'Anjali Deshmukh' });
    expect(within(card).getByText('“Moving to Mumbai”')).toBeInTheDocument();
    expect(adapter.mock.calls[0]![0].params).toMatchObject({ status: 'PENDING' });
    await user.click(within(card).getByRole('button', { name: 'Delete account' }));

    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('This cannot be undone.')).toBeInTheDocument();
    expect(within(dialog).getByText(/memberships stay in your records/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Delete account' }));

    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/manage/delete-requests/31/approve' && c.method === 'patch')).toBe(true));
    await waitFor(() => expect(screen.queryByRole('article', { name: 'Anjali Deshmukh' })).not.toBeInTheDocument());
  });

  it('rejecting needs a reason and sends it', async () => {
    const user = userEvent.setup();
    const adapter = useServer((c) => {
      if (c.url === '/manage/delete-requests') return { data: page([pending]) };
      if (c.url === '/manage/delete-requests/31/reject') return { data: { id: 31, status: 'REJECTED' } };
      return undefined;
    });
    renderBranch();

    const card = await screen.findByRole('article', { name: 'Anjali Deshmukh' });
    await user.click(within(card).getByRole('button', { name: 'Reject' }));
    const dialog = await screen.findByRole('dialog');
    const confirm = within(dialog).getByRole('button', { name: 'Reject' });
    expect(confirm).toBeDisabled();
    await user.type(within(dialog).getByRole('textbox'), 'Fees are due');
    await user.click(confirm);

    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/manage/delete-requests/31/reject')).toBe(true));
    const call = adapter.mock.calls.find(([c]) => c.url === '/manage/delete-requests/31/reject')![0];
    expect(JSON.parse(call.data as string)).toEqual({ reason: 'Fees are due' });
  });

  it('a request decided elsewhere is dropped with a message', async () => {
    const user = userEvent.setup();
    useServer((c) => {
      if (c.url === '/manage/delete-requests') return { data: page([pending]) };
      if (c.url === '/manage/delete-requests/31/approve')
        return { status: 422, data: { success: false, errorCode: 'INVALID_STATUS_TRANSITION', message: 'This request was already processed' } };
      return undefined;
    });
    renderBranch();

    await user.click(within(await screen.findByRole('article', { name: 'Anjali Deshmukh' })).getByRole('button', { name: 'Delete account' }));
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Delete account' }));

    expect(await screen.findByText('This request was already processed')).toBeInTheDocument();
  });

  it('Processed lists decided requests with their outcome and no actions', async () => {
    useServer((c) => (c.url === '/manage/delete-requests' ? { data: page([pending, rejected, done]) } : undefined));
    renderBranch('/branch/delete-requests?status=PROCESSED');

    const rejectedCard = await screen.findByRole('article', { name: 'Vikram Rao' });
    expect(within(rejectedCard).getByText('Rejected')).toBeInTheDocument();
    expect(within(rejectedCard).getByText(/Fees are due/)).toBeInTheDocument();
    expect(within(rejectedCard).queryByRole('button')).not.toBeInTheDocument();
    expect(screen.getByRole('article', { name: 'Deleted member' })).toBeInTheDocument();
    expect(screen.getByText('Account deleted')).toBeInTheDocument();
    expect(screen.queryByRole('article', { name: 'Anjali Deshmukh' })).not.toBeInTheDocument();
  });

  it('shows the empty state when nothing is pending', async () => {
    useServer((c) => (c.url === '/manage/delete-requests' ? { data: page([]) } : undefined));
    renderBranch();
    expect(await screen.findByText('No pending deletion requests.')).toBeInTheDocument();
  });
});

describe('deletion notifications', () => {
  it('open the deletion requests for staff and Your data for the member', () => {
    expect(destinationFor('ACCOUNT_DELETION_REQUESTED', 'GYM_OWNER')).toBe('/owner/delete-requests');
    expect(destinationFor('ACCOUNT_DELETION_REQUESTED', 'BRANCH_ADMIN')).toBe('/branch/delete-requests');
    expect(destinationFor('ACCOUNT_DELETION_REJECTED', 'MEMBER')).toBe('/app/me/data');
    expect(destinationFor('ACCOUNT_DELETION_REQUESTED', 'MEMBER')).toBeNull();
  });
});
