import { afterEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { platformRoutes } from './routes';
import { periodEnd } from './api';

type Reply = { status?: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;

/** Answers API calls from `handler`; anything unhandled is a 404 envelope. */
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

const renderPlatform = (path: string) => {
  signIn('PLATFORM_ADMIN');
  const router = createMemoryRouter([{ path: '/platform', children: platformRoutes }], { initialEntries: [path] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
};

const page = <T,>(items: T[]) => ({ items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 });

const gym = (status: string) => ({
  id: 7,
  gymCode: status === 'PENDING' ? null : 'GYM0007',
  name: 'Iron Temple Fitness',
  ownerName: 'Rahul Sharma',
  email: 'rahul.sharma@irontemple.in',
  phone: '9876543210',
  address: '4th Block, 80 Feet Road',
  city: 'Bengaluru',
  state: 'Karnataka',
  timezone: 'Asia/Kolkata',
  status,
  createdAt: '2026-09-28T06:12:45Z',
  approvedAt: status === 'PENDING' ? null : '2026-10-01T05:00:00Z',
  owner: { id: 41, fullName: 'Rahul Sharma', email: 'rahul.sharma@irontemple.in', phone: '9876543210', status: 'ACTIVE' },
  branches: [{ id: 11, branchCode: 'GYM0007-B01', name: 'Koramangala', city: 'Bengaluru', phone: '9876543210', status: 'ACTIVE' }],
  usage: { activeBranches: 1, maxBranches: 1, activeMembers: 0, maxMembers: 200 },
  currentSubscription: null,
  upcomingSubscription: null,
});

afterEach(() => vi.restoreAllMocks());

describe('platform dashboard', () => {
  it('renders the KPIs and the needs-action counts from the API', async () => {
    useServer((config) => {
      if (config.url === '/platform/dashboard')
        return {
          data: {
            gymsByStatus: { PENDING: 3, ACTIVE: 42, REJECTED: 2, GRACE: 4, ON_HOLD: 1, BLOCKED: 2, DELETION_SCHEDULED: 0, DELETED: 0 },
            totalGyms: 52,
            pendingRequests: 3,
            revenue: { thisMonth: 45980, thisYear: 512340, currency: 'INR' },
            renewalsDueIn15Days: 6,
            inactiveGyms: 1,
            inactiveGymList: [{ id: 12, gymCode: 'GYM0012', name: 'Shakti Fitness', lastLoginAt: null }],
          },
        };
      if (config.url === '/platform/renewals-due') return { data: page([]) };
      return undefined;
    });
    renderPlatform('/platform');

    expect(await screen.findByText('52', {}, { timeout: 15_000 })).toBeInTheDocument();
    expect(screen.getByText('₹45,980')).toBeInTheDocument();
    expect(screen.getByText('₹5,12,340')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /3\s*Gym requests/ })).toHaveAttribute('href', '/platform/gym-requests');
    expect(screen.getByRole('link', { name: /6\s*Renewals in 15 days/ })).toHaveAttribute('href', '/platform/renewals?days=15');
    expect(screen.getByText('Last login: Never')).toBeInTheDocument();
    expect(await screen.findByText('No renewals due in the next 15 days.')).toBeInTheDocument();
  });

  it('shows active members, 12 months of revenue and AI usage against the daily cap (M6.1)', async () => {
    const months = Array.from({ length: 12 }, (_, i) => ({ month: `2026-${String(i + 1).padStart(2, '0')}`, amount: i === 9 ? 45980 : i === 8 ? 12000 : 0 }));
    useServer((config) => {
      if (config.url === '/platform/dashboard')
        return {
          data: {
            gymsByStatus: { ACTIVE: 2 },
            totalGyms: 2,
            pendingRequests: 0,
            revenue: { thisMonth: 45980, thisYear: 57980, currency: 'INR' },
            renewalsDueIn15Days: 0,
            inactiveGyms: 0,
            inactiveGymList: [],
            activeMembers: 1234,
            revenueByMonth: months,
            aiUsage: { today: 200, globalDailyCap: 200, last30Days: 4310, membersLast30Days: 87 },
          },
        };
      if (config.url === '/platform/renewals-due') return { data: page([]) };
      return undefined;
    });
    renderPlatform('/platform');

    expect(await screen.findByText('1,234')).toBeInTheDocument();
    expect(screen.getByText('Active members')).toBeInTheDocument();
    expect(screen.getByText(/₹57,980 recorded in 12 months\. Best month: Oct 2026 \(₹45,980\)\./)).toBeInTheDocument();
    expect(screen.getByText(/200 of 200 AI replies used today/)).toBeInTheDocument();
    expect(screen.getByText(/Daily limit reached/)).toBeInTheDocument();
    expect(screen.getByText('4,310 AI replies in the last 30 days · 87 members chatting')).toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: 'See all' }).some((a) => a.getAttribute('href') === '/platform/ai-usage')).toBe(true);
  });
});

describe('gym detail danger zone', () => {
  it.each([
    ['ACTIVE', ['Put on hold', 'Block gym'], ['Activate gym']],
    ['GRACE', ['Put on hold', 'Block gym', 'Activate gym'], []],
    ['ON_HOLD', ['Block gym', 'Activate gym'], ['Put on hold']],
    ['BLOCKED', ['Activate gym'], ['Put on hold', 'Block gym']],
  ])('%s shows only the allowed actions', async (status, shown, hidden) => {
    useServer((config) => (config.url === '/platform/gyms/7' ? { data: gym(status) } : undefined));
    renderPlatform('/platform/gyms/7');

    const zone = (await screen.findByRole('heading', { name: 'Danger zone' })).closest('section')!;
    for (const name of shown) expect(within(zone).getByRole('button', { name })).toBeInTheDocument();
    for (const name of hidden) expect(within(zone).queryByRole('button', { name })).not.toBeInTheDocument();
  });

  it('hides the danger zone and Record renewal for a pending gym', async () => {
    useServer((config) => (config.url === '/platform/gyms/7' ? { data: gym('PENDING') } : undefined));
    renderPlatform('/platform/gyms/7');

    expect(await screen.findByText('This gym is waiting for approval.')).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Danger zone' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Record renewal' })).not.toBeInTheDocument();
  });
});

describe('gym request', () => {
  it('requires a reason before rejecting and sends it', async () => {
    const user = userEvent.setup();
    const adapter = useServer((config) => {
      if (config.url === '/platform/gyms/7' && config.method === 'get') return { data: gym('PENDING') };
      if (config.url === '/platform/gyms') return { data: page([]) };
      if (config.url === '/platform/gyms/7/reject') return { data: { id: 7, status: 'REJECTED' } };
      return undefined;
    });
    renderPlatform('/platform/gym-requests/7');

    await user.click(await screen.findByRole('button', { name: 'Reject' }));
    const confirm = await screen.findByRole('button', { name: 'Reject registration' });
    expect(confirm).toBeDisabled();

    await user.type(screen.getByLabelText(/^Reason/), 'Gym address could not be verified.');
    expect(confirm).toBeEnabled();
    await user.click(confirm);

    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/platform/gyms/7/reject')).toBe(true));
    const call = adapter.mock.calls.find(([c]) => c.url === '/platform/gyms/7/reject')![0];
    expect(JSON.parse(call.data as string)).toEqual({ reason: 'Gym address could not be verified.' });
  });
});

describe('plan form', () => {
  it('shows server field errors under their fields', async () => {
    const user = userEvent.setup();
    useServer((config) => {
      if (config.url === '/platform/subscription-plans' && config.method === 'get') return { data: page([]) };
      if (config.url === '/platform/subscription-plans' && config.method === 'post')
        return {
          status: 409,
          data: { success: false, errorCode: 'DUPLICATE', message: 'A plan with this name already exists', fieldErrors: [{ field: 'name', message: 'Name is already used' }] },
        };
      return undefined;
    });
    renderPlatform('/platform/plans/new');

    const sheet = await screen.findByRole('dialog');
    await user.type(within(sheet).getByLabelText('Name'), 'Starter Monthly');
    await user.type(within(sheet).getByLabelText('Price (₹)'), '999');
    await user.type(within(sheet).getByLabelText('Maximum branches'), '1');
    await user.click(within(sheet).getByRole('button', { name: 'Add plan' }));

    expect(await within(sheet).findByText('Name is already used')).toBeInTheDocument();
    expect(within(sheet).getByLabelText('Name')).toHaveAttribute('aria-invalid', 'true');
  });
});

describe('subscription period (D11)', () => {
  it('ends a day before the same date next month or year, clamping short months', () => {
    expect(periodEnd('2026-10-01', 'MONTHLY')).toBe('2026-10-31');
    expect(periodEnd('2026-11-01', 'YEARLY')).toBe('2027-10-31');
    expect(periodEnd('2027-01-31', 'MONTHLY')).toBe('2027-02-27');
  });
});

describe('add gym (add-on)', () => {
  const fill = async (user: ReturnType<typeof userEvent.setup>, sheet: HTMLElement) => {
    await user.type(within(sheet).getByLabelText('Gym name'), 'Iron Temple Fitness');
    await user.type(within(sheet).getAllByLabelText('City')[0]!, 'Bengaluru');
    await user.type(within(sheet).getByLabelText('State'), 'Karnataka');
    await user.type(within(sheet).getByLabelText('Branch name'), 'Koramangala');
    await user.type(within(sheet).getAllByLabelText('City')[1]!, 'Bengaluru');
    await user.type(within(sheet).getByLabelText('Your full name'), 'Rahul Sharma');
    await user.type(within(sheet).getByLabelText('Email'), 'rahul@irontemple.in');
    await user.type(within(sheet).getByLabelText('Mobile number'), '9876543210');
    await user.click(within(sheet).getByRole('button', { name: 'Add gym' }));
  };

  it('posts the registration groups without a password and opens the new request', async () => {
    const user = userEvent.setup();
    let body: { gym?: unknown; owner?: unknown } | null = null;
    useServer((config) => {
      if (config.url === '/platform/gyms' && config.method === 'get') return { data: page([]) };
      if (config.url === '/platform/gyms' && config.method === 'post') {
        body = JSON.parse(config.data as string);
        return { status: 201, data: gym('PENDING') };
      }
      if (config.url === '/platform/gyms/7') return { data: gym('PENDING') };
      return undefined;
    });
    renderPlatform('/platform/gyms/new');

    const sheet = await screen.findByRole('dialog');
    expect(within(sheet).queryByLabelText(/password/i)).not.toBeInTheDocument();
    await fill(user, sheet);

    await waitFor(() => expect(body).not.toBeNull());
    expect(body!.owner).toEqual({ fullName: 'Rahul Sharma', email: 'rahul@irontemple.in', phone: '9876543210' });
    expect(body!.gym).toMatchObject({ name: 'Iron Temple Fitness', city: 'Bengaluru', state: 'Karnataka' });
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Add gym' })).not.toBeInTheDocument());
  }, 40000); // eight typed fields in an antd form render slowly in jsdom

  it('shows a duplicate owner email under the field', async () => {
    const user = userEvent.setup();
    useServer((config) => {
      if (config.url === '/platform/gyms' && config.method === 'get') return { data: page([]) };
      if (config.url === '/platform/gyms' && config.method === 'post')
        return {
          status: 409,
          data: { success: false, errorCode: 'DUPLICATE', message: 'Exists', fieldErrors: [{ field: 'owner.email', message: 'Email is already registered' }] },
        };
      return undefined;
    });
    renderPlatform('/platform/gyms/new');
    const sheet = await screen.findByRole('dialog');
    await fill(user, sheet);
    expect(await within(sheet).findByText('Email is already registered')).toBeInTheDocument();
  }, 40000);
});

describe('test email (add-on)', () => {
  const settings = { gracePeriodDays: 7, deletionRetentionDays: 90, chatRetentionDays: 7, registrationUrl: 'https://example.com/register-gym/x' };
  const serve = (reply: Reply) =>
    useServer((config) => {
      if (config.url === '/platform/settings') return { data: settings };
      if (config.url === '/platform/settings/test-email' && config.method === 'post') return reply;
      return undefined;
    });

  it('shows the masked recipient when delivered', async () => {
    const user = userEvent.setup();
    serve({ data: { delivered: true, provider: 'BREVO', to: 'r***@example.com' } });
    renderPlatform('/platform/settings');
    await user.click(await screen.findByRole('button', { name: 'Send test email to rahul@example.com' }));
    expect(await screen.findByText(/Sent to r\*\*\*@example.com through BREVO/)).toBeInTheDocument();
  });

  it("shows the provider's reason and what to check when not delivered", async () => {
    const user = userEvent.setup();
    serve({ data: { delivered: false, provider: 'BREVO', reason: 'Brevo did not accept the email: HTTP 401 (unauthorized)' } });
    renderPlatform('/platform/settings');
    await user.click(await screen.findByRole('button', { name: /Send test email/ }));
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('HTTP 401 (unauthorized)');
    expect(alert).toHaveTextContent('verified in Brevo');
  });

  it('explains the hourly limit', async () => {
    const user = userEvent.setup();
    serve({ status: 429, data: { success: false, errorCode: 'RATE_LIMITED', message: 'Too many' } });
    renderPlatform('/platform/settings');
    await user.click(await screen.findByRole('button', { name: /Send test email/ }));
    expect(await screen.findByText('You can send 5 test emails an hour. Try again later.')).toBeInTheDocument();
  });
});
