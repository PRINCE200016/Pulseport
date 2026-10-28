import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { configure, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { ownerRoutes } from './routes';

// Pages are lazy route modules: the first import of each can take a few seconds in jsdom
configure({ asyncUtilTimeout: 10000 });

type Reply = { status: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;

/** Answers API calls from a handler; anything unhandled is a 404 envelope. */
const useServer = (handler: Handler) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const { status, data = {} } = handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: 'Not found' } };
    const response = { status, data, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('request failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const ok = (data: unknown, status = 200): Reply => ({ status, data: { success: true, data } });
const page = (items: unknown[]) => ok({ items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 });
const is = (config: InternalAxiosRequestConfig, method: string, url: string) => config.method === method && config.url === url;

const branch = { id: 11, branchCode: 'GYM0007-B01', name: 'Koramangala', city: 'Bengaluru', status: 'ACTIVE', attendanceEnabled: false };
const usage = (branchesUsed: number, branchesMax: number | null) => ({ branchesUsed, branchesMax, membersUsed: 42, membersMax: 200 });

const renderOwner = (path: string) => {
  const router = createMemoryRouter([{ path: '/owner', children: ownerRoutes }], { initialEntries: [path] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <App>
        <RouterProvider router={router} />
      </App>
    </QueryClientProvider>,
  );
  return router;
};

const sheet = async () => (await screen.findAllByRole('dialog')).at(-1)!;
const type = (label: string | RegExp, value: string, scope: HTMLElement) => fireEvent.change(within(scope).getByLabelText(label), { target: { value } });

// Warm the lazy page modules once so each test measures the screen, not the module transform
beforeAll(async () => {
  await Promise.all([import('./BranchesPage'), import('./BranchAdminsPage'), import('./PlansPage'), import('./SubscriptionPage')]);
}, 60000);
beforeEach(() => signIn('GYM_OWNER'));
afterEach(() => vi.restoreAllMocks());

describe('branches', () => {
  it('shows the plan limit dialog when the server refuses a new branch', async () => {
    const adapter = useServer((config) => {
      if (is(config, 'get', '/owner/branches')) return page([branch]);
      if (is(config, 'get', '/owner/subscription')) return ok({ usage: usage(1, 3), subscriptions: [] });
      if (is(config, 'post', '/owner/branches'))
        return {
          status: 422,
          data: {
            success: false,
            errorCode: 'PLAN_LIMIT_REACHED',
            message: 'Your plan allows 1 active branch. Upgrade your plan to add more.',
            fieldErrors: [{ field: 'branches', message: 'Plan limit of 1 active branches reached' }],
          },
        };
    });
    renderOwner('/owner/branches/new');

    const form = await sheet();
    type('Branch name', 'Indiranagar', form);
    type('City', 'Bengaluru', form);
    fireEvent.click(within(form).getByRole('button', { name: 'Add branch' }));

    expect(await screen.findByText('Your plan allows 1 active branch. Upgrade your plan to add more.')).toBeInTheDocument();
    expect(screen.getByText('Contact SYNO to upgrade.')).toBeInTheDocument();
    const post = adapter.mock.calls.find(([c]) => c.method === 'post')![0];
    expect(JSON.parse(post.data as string)).toEqual({ name: 'Indiranagar', city: 'Bengaluru' });
  });

  it('disables Add branch at the limit and says why', async () => {
    useServer((config) => {
      if (is(config, 'get', '/owner/branches')) return page([branch]);
      if (is(config, 'get', '/owner/subscription')) return ok({ usage: usage(1, 1), subscriptions: [] });
    });
    renderOwner('/owner/branches');
    expect(await screen.findByText('1 of 1 branch used')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Add branch/ })).toBeDisabled();
    expect(screen.getByText('Upgrade your plan to add more branches. Contact SYNO.')).toBeInTheDocument();
  });
});

describe('membership plan form', () => {
  it('validates on the client, then shows server field errors under their field', async () => {
    const adapter = useServer((config) => {
      if (is(config, 'get', '/owner/membership-plans')) return page([]);
      if (is(config, 'get', '/owner/branches')) return page([branch]);
      if (is(config, 'post', '/owner/membership-plans'))
        return {
          status: 409,
          data: { success: false, errorCode: 'DUPLICATE', message: 'Duplicate', fieldErrors: [{ field: 'name', message: 'A plan with this name already exists here' }] },
        };
    });
    renderOwner('/owner/plans/new');
    const form = await sheet();

    fireEvent.click(within(form).getByRole('button', { name: 'Add plan' }));
    expect((await within(form).findAllByText('This field is required.')).length).toBe(3);

    type('Plan name', '3 Month Gold', form);
    type('Duration in days', '30', form);
    type('Price', '1500', form);
    fireEvent.click(within(form).getByRole('button', { name: 'Add plan' }));
    // a single-branch plan needs its branch
    expect(await within(form).findByText('Choose an active branch.')).toBeInTheDocument();
    expect(adapter.mock.calls.some(([c]) => c.method === 'post')).toBe(false);

    fireEvent.click(within(form).getByLabelText('All branches'));
    type('Duration in days', '90', form);
    fireEvent.click(within(form).getByRole('button', { name: 'Add plan' }));
    expect(await within(form).findByText('A plan with this name already exists here')).toBeInTheDocument();
    const post = adapter.mock.calls.find(([c]) => c.method === 'post')![0];
    expect(JSON.parse(post.data as string)).toEqual({ name: '3 Month Gold', accessType: 'ALL_BRANCHES', durationDays: 90, price: 1500, benefits: [] });
  }, 40000); // antd forms render slowly in jsdom

  it('sends the description and cleaned benefits from suggestions and typed lines (D47)', async () => {
    const adapter = useServer((config) => {
      if (is(config, 'get', '/owner/membership-plans')) return page([]);
      if (is(config, 'get', '/owner/branches')) return page([branch]);
      if (is(config, 'post', '/owner/membership-plans')) return { status: 201, data: { success: true, data: { id: 9, name: 'Gold' } } };
    });
    renderOwner('/owner/plans/new');
    const form = await sheet();
    type('Plan name', 'Gold', form);
    fireEvent.click(within(form).getByLabelText('All branches'));
    type('Duration in days', '180', form);
    type('Price', '7500', form);
    type('Short description (optional)', '  Most popular  ', form);

    fireEvent.click(within(form).getByRole('button', { name: 'Locker' }));
    // A used suggestion leaves the quick-add list
    expect(within(form).queryByRole('button', { name: 'Locker' })).not.toBeInTheDocument();
    fireEvent.click(within(form).getByRole('button', { name: /Add benefit/ }));
    fireEvent.change(within(form).getByRole('textbox', { name: 'Benefit 2' }), { target: { value: '  2 trainer sessions ' } });
    fireEvent.click(within(form).getByRole('button', { name: /Add benefit/ }));
    fireEvent.click(within(form).getByRole('button', { name: /Add benefit/ }));
    fireEvent.change(within(form).getByRole('textbox', { name: 'Benefit 4' }), { target: { value: 'locker' } });
    fireEvent.click(within(form).getByRole('button', { name: 'Remove 2 trainer sessions' }));
    fireEvent.click(within(form).getByRole('button', { name: /Add benefit/ }));
    fireEvent.change(within(form).getByRole('textbox', { name: 'Benefit 4' }), { target: { value: 'Diet plan' } });

    fireEvent.click(within(form).getByRole('button', { name: 'Add plan' }));
    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.method === 'post')).toBe(true));
    const post = adapter.mock.calls.find(([c]) => c.method === 'post')![0];
    // Blank line dropped, "locker" repeat removed, text trimmed
    expect(JSON.parse(post.data as string)).toMatchObject({ description: 'Most popular', benefits: ['Locker', 'Diet plan'] });
  }, 90000); // many antd inputs: slow in jsdom under load
});

describe('branch admin create', () => {
  it('creates an admin without email and shows the staff ID and password once (D80)', async () => {
    const adapter = useServer((config) => {
      if (is(config, 'get', '/owner/branch-admins')) return page([]);
      if (is(config, 'get', '/owner/branches')) return page([branch]);
      if (is(config, 'post', '/owner/branch-admins'))
        return ok({ id: 52, fullName: 'Priya Nair', email: null, staffCode: 'GYM0001-B02-M1', temporaryPassword: 'Xy7#kLm2pQ9z', branchName: 'Koramangala', status: 'ACTIVE', mustChangePassword: true }, 201);
    });
    const router = renderOwner('/owner/branch-admins/new');
    const form = await sheet();
    expect(within(form).queryByLabelText(/password/i)).not.toBeInTheDocument();

    type('Full name', 'Priya Nair', form);
    fireEvent.mouseDown(within(form).getByRole('combobox', { name: 'Branch' }));
    fireEvent.click(await screen.findByTitle('Koramangala'));
    fireEvent.click(within(form).getByRole('button', { name: 'Add branch admin' }));

    // Both dialogs share the test id, so the once-only one is found by its text
    const dialog = (await screen.findByText(/Shown only once/, {}, { timeout: 15_000 })).closest('[role=dialog]') as HTMLElement;
    expect(within(dialog).getByText('GYM0001-B02-M1')).toBeInTheDocument();
    expect(within(dialog).getByText('Xy7#kLm2pQ9z')).toBeInTheDocument();
    expect(within(dialog).getByText(/Shown only once/)).toBeInTheDocument();
    const post = adapter.mock.calls.find(([c]) => c.method === 'post')![0];
    expect(JSON.parse(post.data as string)).toEqual({ fullName: 'Priya Nair', branchId: 11 });

    fireEvent.click(within(dialog).getByRole('button', { name: 'Done' }));
    await waitFor(() => expect(router.state.location.pathname).toBe('/owner/branch-admins'));
    expect(screen.queryByText('Xy7#kLm2pQ9z')).not.toBeInTheDocument();
  }, 40000);

  it('resets the password and shows the new one once; the staff ID and a missing email are listed (D80)', async () => {
    const admin = { id: 52, fullName: 'Priya Nair', email: null, staffCode: 'GYM0001-B02-M1', branchName: 'Koramangala', branchCode: 'B02', status: 'ACTIVE', mustChangePassword: false };
    useServer((config) => {
      if (is(config, 'get', '/owner/branch-admins/52')) return ok(admin);
      if (is(config, 'post', '/owner/branch-admins/52/reset-password')) return ok({ ...admin, mustChangePassword: true, temporaryPassword: 'Nw4$pass8Kq' });
    });
    renderOwner('/owner/branch-admins/52');
    expect(await screen.findByText('GYM0001-B02-M1')).toBeInTheDocument();
    fireEvent.click(await screen.findByRole('button', { name: 'Reset password' }));
    const confirm = await screen.findByRole('dialog');
    fireEvent.click(within(confirm).getByRole('button', { name: 'Reset password' }));
    // Both dialogs share the test id, so the once-only one is found by its text
    const dialog = (await screen.findByText(/Shown only once/, {}, { timeout: 15_000 })).closest('[role=dialog]') as HTMLElement;
    expect(within(dialog).getByText('Nw4$pass8Kq')).toBeInTheDocument();
  }, 40000);
});

describe('my subscription', () => {
  const period = { id: 15, planName: 'Starter Monthly', startDate: '2026-10-01', endDate: '2026-10-31', graceEndDate: '2026-11-07', status: 'ACTIVE', amountPaid: 999, paidOn: '2026-10-01' };
  const plan = { name: 'Starter Monthly', billingCycle: 'MONTHLY', price: 999, maxBranches: 1, maxMembers: null, aiBuddyEnabled: false };

  it('shows the current period, limits and history', async () => {
    useServer(() => ok({ gymStatus: 'ACTIVE', plan, current: { ...period, daysLeft: 20 }, paidUntil: '2026-10-31', usage: { ...usage(1, 1), membersMax: null }, subscriptions: [period] }));
    renderOwner('/owner/subscription');
    expect(await screen.findByText('Paid until 31 Oct 2026')).toBeInTheDocument();
    expect(screen.getByText('20 days left')).toBeInTheDocument();
    expect(screen.getByText('1 of 1 branch used')).toBeInTheDocument();
    expect(screen.getByText('42 members, unlimited')).toBeInTheDocument();
    expect(screen.getByText('Pulse Buddy: not included')).toBeInTheDocument();
    expect(screen.getByText('History')).toBeInTheDocument();
  });

  it('explains the grace period', async () => {
    useServer(() => ok({ gymStatus: 'GRACE', plan, current: { ...period, daysLeft: -3 }, usage: usage(1, 1), subscriptions: [period] }));
    renderOwner('/owner/subscription');
    expect(await screen.findByText('Ended 31 Oct 2026. Service continues until 07 Nov 2026.')).toBeInTheDocument();
  });

  it('shows the empty state without a subscription', async () => {
    useServer(() => ok({ gymStatus: 'ACTIVE', plan: null, current: null, upcoming: null, usage: { branchesUsed: 1, branchesMax: null, membersUsed: 0, membersMax: null }, subscriptions: [] }));
    renderOwner('/owner/subscription');
    expect(await screen.findByText('No active subscription. Contact SYNO to renew.')).toBeInTheDocument();
  });

  it('shows the error with a retry and the request id', async () => {
    let calls = 0;
    useServer(() =>
      ++calls === 1
        ? { status: 500, data: { success: false, errorCode: 'INTERNAL_ERROR', message: 'An unexpected internal error occurred', requestId: 'abc123' } }
        : ok({ gymStatus: 'ACTIVE', plan, current: { ...period, daysLeft: 20 }, usage: usage(1, 1), subscriptions: [] }),
    );
    renderOwner('/owner/subscription');
    expect(await screen.findByText('Ref: abc123')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('20 days left')).toBeInTheDocument();
  });
});
