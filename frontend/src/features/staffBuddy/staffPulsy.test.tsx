import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { MotionGlobalConfig } from 'motion/react';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { staffRoutes } from '../staff/routes';
import { ownerRoutes } from '../owner/routes';
import { platformRoutes } from '../platform/routes';
import { actionRoute } from './api';

type Reply = { status?: number; data?: unknown };

const LONG = { timeout: 20000 };
const page = <T,>(items: T[]) => ({ items, page: 0, size: 50, totalItems: items.length, totalPages: items.length ? 1 : 0 });

/** A fake backend that keeps the chat history like the real one: a chat adds the question and Pulsy's answer. */
const useServer = (usage: Record<string, unknown>, answer: (body: Record<string, unknown>) => Reply) => {
  const history: { id: number; sender: string; content: string; createdAt: string }[] = [];
  const bodies: Record<string, unknown>[] = [];
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    let reply: Reply | undefined;
    if (config.url === '/staff-buddy/usage') reply = { data: usage };
    else if (config.url === '/staff-buddy/messages' && config.method === 'get') reply = { data: page([...history].reverse()) };
    else if (config.url === '/staff-buddy/consent') reply = { data: { ...usage, consentGiven: JSON.parse(config.data as string).consent } };
    else if (config.url === '/staff-buddy/chat') {
      const body = JSON.parse(config.data as string) as Record<string, unknown>;
      bodies.push(body);
      reply = answer(body);
      if ((reply.status ?? 200) < 400) {
        history.push({ id: history.length + 1, sender: 'STAFF', content: String(body.message ?? body.intent), createdAt: new Date().toISOString() });
        history.push({ id: history.length + 1, sender: 'BUDDY', content: (reply.data as { reply: string }).reply, createdAt: new Date().toISOString() });
      }
    } else if (config.url === '/owner/branches') reply = { data: page([{ id: 11, name: 'Kothrud', status: 'ACTIVE' }]) };
    const status = reply?.status ?? (reply ? 200 : 404);
    const data = status < 400 ? { success: true, data: reply?.data } : (reply?.data ?? { success: false, errorCode: 'NOT_FOUND', message: `No mock for ${config.url}` });
    const response = { status, data, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return { adapter, bodies };
};

const renderOwner = (path: string) => {
  signIn('GYM_OWNER', { fullName: 'Priya Nair' });
  const router = createMemoryRouter([{ path: '/owner', children: [...staffRoutes('GYM_OWNER'), ...ownerRoutes] }], { initialEntries: [path] });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
  return router;
};

const ready = { date: '2026-10-13', used: 1, limit: 30, remaining: 29, planEnabled: true, consentGiven: true };

beforeAll(() => {
  MotionGlobalConfig.skipAnimations = true;
});
afterEach(() => vi.restoreAllMocks());

describe('Pulsy action routes', () => {
  it('opens each role\'s own screens', () => {
    expect(actionRoute('APPROVALS', 'GYM_OWNER')).toBe('/owner/approvals');
    expect(actionRoute('APPROVALS', 'BRANCH_ADMIN')).toBe('/branch/approvals');
    expect(actionRoute('NEW_ANNOUNCEMENT', 'BRANCH_ADMIN')).toBe('/branch/announcements/new');
    expect(actionRoute('GYM_REQUESTS', 'PLATFORM_ADMIN')).toBe('/platform/gym-requests');
    expect(actionRoute('REPORTS', 'GYM_OWNER')).toBe('/owner/reports');
  });
});

describe('Staff Pulsy page', () => {
  it('asks a quick question in the UI language and opens the screen Pulsy points to', async () => {
    const { bodies } = useServer(ready, () => ({ data: { reply: 'Kothrud: 2 waiting.', actions: [{ action: 'APPROVALS', count: 2 }], draft: null, fallback: false, remaining: 29 } }));
    const router = renderOwner('/owner/pulsy');

    fireEvent.click(await screen.findByRole('button', { name: 'How are my branches doing?' }, LONG));
    expect(await screen.findByText('Kothrud: 2 waiting.', {}, LONG)).toBeInTheDocument();
    expect(bodies[0]).toEqual({ intent: 'BRANCHES', message: 'How are my branches doing?', language: 'ENGLISH' });

    fireEvent.click(await screen.findByRole('button', { name: /Approvals\s*2/ }, LONG));
    await waitFor(() => expect(router.state.location.pathname).toBe('/owner/approvals'));
  }, 40000);

  it('turns a draft into a filled New announcement form; Pulsy never posts it', async () => {
    useServer(ready, () => ({
      data: { reply: 'Here is a draft.', actions: [], draft: { kind: 'ANNOUNCEMENT', title: 'Diwali timings', text: 'Open 6-11 am on 1 Nov.' }, fallback: false, remaining: 28 },
    }));
    const router = renderOwner('/owner/pulsy');

    fireEvent.change(await screen.findByRole('textbox', { name: 'Ask Pulsy' }, LONG), { target: { value: 'Draft Diwali timings' } });
    fireEvent.click(screen.getByRole('button', { name: /Send/ }));
    const draft = await screen.findByRole('region', { name: 'Draft announcement' }, LONG);
    expect(within(draft).getByText('Open 6-11 am on 1 Nov.')).toBeInTheDocument();

    fireEvent.click(within(draft).getByRole('button', { name: 'Use in announcement' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/owner/announcements/new'));
    const sheet = await screen.findByRole('dialog', {}, LONG);
    expect(within(sheet).getByLabelText(/Title/)).toHaveValue('Diwali timings');
    expect(within(sheet).getByLabelText(/Message/)).toHaveValue('Open 6-11 am on 1 Nov.');
  }, 40000);

  it('asks for the AI consent before free questions, while quick questions still work', async () => {
    const { adapter } = useServer({ ...ready, consentGiven: false }, () => ({ data: { reply: 'ok', actions: [], fallback: false, remaining: 30 } }));
    renderOwner('/owner/pulsy');

    expect(await screen.findByText('Turn on AI answers', {}, LONG)).toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'Ask Pulsy' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Who needs a call?' })).toBeEnabled();
    fireEvent.click(screen.getByRole('button', { name: 'I agree, turn on' }));
    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/staff-buddy/consent' && JSON.parse(c.data as string).consent === true)).toBe(true));
    expect(await screen.findByRole('textbox', { name: 'Ask Pulsy' }, LONG)).toBeInTheDocument();
  }, 40000);

  it('explains when the gym plan has no AI answers', async () => {
    useServer({ ...ready, planEnabled: false, limit: 0, remaining: 0 }, () => ({ data: { reply: 'ok', actions: [], fallback: false, remaining: 0 } }));
    renderOwner('/owner/pulsy');
    expect(await screen.findByText("AI answers are not part of your gym's plan.", {}, LONG)).toBeInTheDocument();
    expect(screen.queryByText('Turn on AI answers')).not.toBeInTheDocument();
  }, 40000);
});

describe('Pulsy brief on the dashboard', () => {
  it('shows the Platform Admin brief with its action buttons', async () => {
    signIn('PLATFORM_ADMIN');
    apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
      const data =
        config.url === '/staff-buddy/brief'
          ? { date: '2026-10-13', scope: 'PulsePort', text: 'On PulsePort: 3 gym requests waiting.', actions: [{ action: 'GYM_REQUESTS', count: 3 }] }
          : config.url === '/platform/dashboard'
            ? { gymsByStatus: {}, totalGyms: 0, pendingRequests: 3, revenue: {}, inactiveGymList: [] }
            : { items: [], page: 0, size: 5, totalItems: 0, totalPages: 0 };
      return { status: 200, data: { success: true, data }, headers: {}, config, statusText: '' };
    });
    const router = createMemoryRouter([{ path: '/platform', children: platformRoutes }], { initialEntries: ['/platform'] });
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <AntdApp>
          <RouterProvider router={router} />
        </AntdApp>
      </QueryClientProvider>,
    );
    const brief = (await screen.findByRole('heading', { name: "Pulsy's brief" }, LONG)).closest('section')!;
    expect(await within(brief).findByText('On PulsePort: 3 gym requests waiting.')).toBeInTheDocument();
    fireEvent.click(within(brief).getByRole('button', { name: /Gym requests\s*3/ }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/platform/gym-requests'));
  }, 40000);
});
