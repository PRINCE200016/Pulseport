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
import { addDays } from './api';
import { isoToday } from '../../utils/format';
import { staffRoutes } from './routes';

vi.setConfig({ testTimeout: 45_000 });

type Reply = { status?: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;

const useServer = (handler: Handler, features: string[] = ['ENQUIRIES']) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply =
      config.url === '/auth/me'
        ? { data: { id: 5, role: 'BRANCH_ADMIN', fullName: 'Priya Nair', planFeatures: features } }
        : handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: `No mock for ${config.url}` } };
    const status = reply.status ?? 200;
    const body = status >= 400 ? reply.data : { success: true, data: reply.data };
    const response = { status, data: body, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const page = <T,>(items: T[]) => ({ items, page: 0, size: 100, totalItems: items.length, totalPages: items.length ? 1 : 0 });
const today = isoToday();
const summary = { byStatus: { NEW: 1, FOLLOW_UP: 1, TRIAL: 0, JOINED: 2, LOST: 0 }, dueToday: 1, overdue: 1, open: 2 };
const rohit = {
  id: 7, branchId: 11, branchName: 'Kothrud', name: 'Rohit Verma', phone: '9876543210', source: 'WALK_IN',
  interest: 'Weight loss', status: 'FOLLOW_UP', nextFollowUp: addDays(today, -2), overdue: true,
};

const renderBranch = (path: string) => {
  signIn('BRANCH_ADMIN', { branchId: 11, fullName: 'Priya Nair' });
  const router = createMemoryRouter([{ path: '/branch', children: staffRoutes('BRANCH_ADMIN') }], { initialEntries: [path] });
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

beforeAll(() => {
  MotionGlobalConfig.skipAnimations = true;
});
afterEach(() => vi.restoreAllMocks());

describe('enquiries (M7.2)', () => {
  it('lists due follow-ups with call and WhatsApp, and adds an enquiry for the own branch', async () => {
    let posted: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/manage/enquiries/summary') return { data: summary };
      if (config.url === '/manage/enquiries' && config.method === 'get') return { data: page([rohit]) };
      if (config.url === '/manage/enquiries' && config.method === 'post') {
        posted = JSON.parse(config.data as string);
        return { status: 201, data: { ...rohit, id: 8 } };
      }
    });
    const router = renderBranch('/branch/enquiries');
    const card = await screen.findByRole('article', { name: 'Rohit Verma' });
    expect(within(card).getByText(/Follow-up overdue since/)).toBeInTheDocument();
    expect(within(card).getByRole('link', { name: 'WhatsApp Rohit Verma' })).toHaveAttribute('href', expect.stringContaining('https://wa.me/919876543210?text='));
    expect(screen.getByText('Due · 2')).toBeInTheDocument();

    fireEvent.click(screen.getAllByRole('button', { name: /Add enquiry/ })[0]);
    const sheet = await screen.findByRole('dialog', { name: 'Add enquiry' });
    fireEvent.change(within(sheet).getByLabelText('Name'), { target: { value: 'Neha Shah' } });
    fireEvent.change(within(sheet).getByLabelText('Mobile number'), { target: { value: '9123456780' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Add enquiry' }));
    await waitFor(() => expect(posted).not.toBeNull());
    expect(posted).toMatchObject({ name: 'Neha Shah', phone: '9123456780', source: 'WALK_IN' });
    expect(posted).not.toHaveProperty('branchId');
    await waitFor(() => expect(router.state.location.pathname).toBe('/branch/enquiries'));
  });

  it('marks an enquiry lost with a reason and gives a trial pass', async () => {
    const calls: { url?: string; body: Record<string, unknown> }[] = [];
    useServer((config) => {
      if (config.url === '/manage/enquiries/summary') return { data: summary };
      if (config.url === '/manage/enquiries' && config.method === 'get') return { data: page([rohit]) };
      if (config.url === '/manage/enquiries/7' && config.method === 'get') return { data: { enquiry: rohit, notes: [] } };
      if (config.method === 'patch' || (config.method === 'post' && config.url?.endsWith('/trial'))) {
        calls.push({ url: config.url, body: JSON.parse(config.data as string) });
        return { data: rohit };
      }
    });
    renderBranch('/branch/enquiries/7');
    const sheet = await screen.findByRole('dialog', { name: 'Rohit Verma' });
    fireEvent.click(within(sheet).getByRole('button', { name: /Give trial pass/ }));
    await waitFor(() => expect(calls).toHaveLength(1));
    expect(calls[0]).toEqual({ url: '/manage/enquiries/7/trial', body: { days: 3 } });

    fireEvent.click(within(sheet).getByRole('button', { name: 'Mark as lost' }));
    expect(await screen.findByText('Mark Rohit Verma as lost?')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText(/^Reason/), { target: { value: 'Joined a gym nearer home' } });
    const confirm = screen.getAllByRole('button', { name: 'Mark as lost' });
    fireEvent.click(confirm[confirm.length - 1]);
    await waitFor(() => expect(calls).toHaveLength(2));
    expect(calls[1]).toEqual({ url: '/manage/enquiries/7/status', body: { status: 'LOST', lostReason: 'Joined a gym nearer home' } });
  });

  it('shows the upgrade card when the plan has no enquiries', async () => {
    useServer(() => undefined, ['FREEZE']);
    renderBranch('/branch/enquiries');
    expect(await screen.findByRole('heading', { name: 'Enquiries and trial passes' })).toBeInTheDocument();
    expect(screen.getByText('Ask the gym owner to upgrade the PulsePort plan to use this.')).toBeInTheDocument();
  });
});
