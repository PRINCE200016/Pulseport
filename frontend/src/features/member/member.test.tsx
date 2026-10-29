import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useState, type ReactElement } from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { HomePage } from './pages/HomePage';
import { LogPage } from './pages/LogPage';
import { JoinPage } from './pages/JoinPage';
import { ProgressPage, toChartRows } from './pages/ProgressPage';
import { editableDays, sleepDuration, sleepRange, SleepPicker, WaterCounter } from './components/inputs';
import { writeFlag } from './storage';

type Reply = { status: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply;

/** Answers API calls without a network, like src/api/axios.test.ts. */
const useServer = (handler: Handler) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const { status, data = {} } = handler(config);
    const response = { status, data, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('request failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};
const ok = (data: unknown): Reply => ({ status: 200, data: { success: true, data } });

const renderRoutes = (path: string, routes: { path: string; element: ReactElement }[]) => {
  const router = createMemoryRouter(
    [...routes, { path: '/pending', element: <div>Pending screen</div> }],
    { initialEntries: [path] },
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
  return router;
};

const home = {
  memberId: 118,
  fullName: 'Rahul Sharma',
  memberCode: 'GYM0007-M0042',
  gymName: 'Iron Temple',
  branchName: 'Koramangala',
  date: '2026-10-11',
  today: { logged: true, steps: 6200, sleepMinutes: 410, waterGlasses: 5, caloriesBurned: 598, workoutMinutes: 45 },
  goals: { stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 },
  healthDataConsent: true,
  membership: { state: 'EXPIRING', paidUntil: '2026-10-14', daysLeft: 3, planName: 'Monthly', alert: true },
  unreadNotifications: 0,
  streak: null,
  buddyMessage: null,
};

describe('member Home', () => {
  beforeEach(() => signIn('MEMBER'));

  it('shows the Today Pulse values, chips and membership alert from /me/home', async () => {
    writeFlag('session', 'pp-pulse-filled', home.date); // ring already filled today: no count-up
    useServer((config) => (config.url === '/me/home' ? ok(home) : { status: 404 }));
    renderRoutes('/app', [{ path: '/app', element: <HomePage /> }]);

    expect(await screen.findByText(/Today: 6,200 of 8,000 steps, 6 h 50 m of 7 h 30 m sleep, 5 of 8 glasses/)).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Rahul');
    expect(screen.getByText('6,200')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /6 h 50 m sleep/ })).toHaveAttribute('href', '/app/log#sleep');
    expect(screen.getByText(/Your membership ends in 3 days/)).toBeInTheDocument();
    // No renewal price or gym contact sent: no nudge buttons (#10)
    expect(screen.queryByRole('link', { name: /Call the gym/ })).not.toBeInTheDocument();
  });

  it('nudges a renewal in the last week with the price, Call and WhatsApp (#10, D71)', async () => {
    writeFlag('session', 'pp-pulse-filled', home.date);
    const nudged = {
      ...home,
      membership: { ...home.membership, renewPlanName: 'Monthly', renewPrice: 1500 },
      contact: { phone: '9876543210', whatsapp: '9876500000' },
    };
    useServer((config) => (config.url === '/me/home' ? ok(nudged) : { status: 404 }));
    renderRoutes('/app', [{ path: '/app', element: <HomePage /> }]);

    expect(await screen.findByText('Renew Monthly for ₹1,500')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Call the gym/ })).toHaveAttribute('href', 'tel:+919876543210');
    const whatsapp = screen.getByRole('link', { name: /WhatsApp/ });
    expect(whatsapp.getAttribute('href')).toBe(
      `https://wa.me/919876500000?text=${encodeURIComponent("Hi, I'd like to renew my Monthly membership.")}`,
    );
  });
});

describe('SleepPicker', () => {
  it('computes the duration across midnight and puts bedtime on the evening before', () => {
    expect(sleepDuration('23:00', '06:30')).toBe(450);
    expect(sleepDuration('00:30', '07:00')).toBe(390);
    const range = sleepRange('2026-10-11', '23:00', '06:30');
    expect(range.sleepStart.startsWith('2026-10-10T23:00:00')).toBe(true);
    expect(range.sleepEnd.startsWith('2026-10-11T06:30:00')).toBe(true);
  });

  it('shows the live duration', () => {
    render(<SleepPicker sleptAt="22:40" wokeAt="06:00" onChange={() => {}} />);
    expect(screen.getByText('7 h 20 m')).toBeInTheDocument();
  });
});

describe('WaterCounter', () => {
  const Harness = () => {
    const [value, setValue] = useState(3);
    return <WaterCounter value={value} goal={8} onChange={setValue} />;
  };

  it('adds a glass with + and fills up to a tapped glass', async () => {
    const user = userEvent.setup();
    render(<Harness />);
    await user.click(screen.getByRole('button', { name: 'One glass more' }));
    expect(screen.getByText('4')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Set to 6 glasses' }));
    expect(screen.getByText('6')).toBeInTheDocument();
    expect(screen.getAllByRole('button', { pressed: true })).toHaveLength(6);
  });
});

describe('Log', () => {
  beforeEach(() => signIn('MEMBER'));

  it('saves steps, sleep and water for the chosen day', async () => {
    const user = userEvent.setup();
    const date = editableDays()[5]!; // yesterday
    const day = { date, steps: 4000, sleepStart: null, sleepEnd: null, waterGlasses: 2, totalCaloriesBurned: 160, workouts: [], editable: true };
    const adapter = useServer((config) => {
      if (config.method === 'put') return ok({ ...day, ...JSON.parse(config.data as string) });
      if (config.url === '/me/logs/daily') return ok(day);
      if (config.url === '/me/goals') return ok({ stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 });
      if (config.url === '/me/weights') return ok([]);
      return ok({});
    });
    renderRoutes(`/app/log?date=${date}`, [{ path: '/app/log', element: <LogPage /> }]);

    const steps = await screen.findByRole('textbox', { name: 'Steps' });
    await user.clear(steps);
    await user.type(steps, '8000');
    await user.click(screen.getByRole('button', { name: 'One glass more' }));
    await user.click(screen.getByRole('button', { name: /Save log/ }));

    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.method === 'put')).toBe(true));
    const put = adapter.mock.calls.find(([c]) => c.method === 'put')![0];
    expect(put.url).toBe(`/me/logs/daily/${date}`);
    expect(JSON.parse(put.data as string)).toEqual({ steps: 8000, sleepStart: null, sleepEnd: null, waterGlasses: 3, mood: null });
  });

  it('marks phone values and shows heart rate and active calories; the mark goes once the value is changed (M7.12)', async () => {
    const user = userEvent.setup();
    const date = editableDays()[5]!;
    const day = { date, steps: 8421, sleepStart: null, sleepEnd: null, waterGlasses: null, totalCaloriesBurned: 300, workouts: [], editable: true,
      stepsFromPhone: true, sleepFromPhone: false, restingHeartRate: 61, activeCalories: 420 };
    useServer((config) => {
      if (config.url === '/me/logs/daily') return ok(day);
      if (config.url === '/me/goals') return ok({ stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 });
      if (config.url === '/me/weights') return ok([]);
      return ok({});
    });
    renderRoutes(`/app/log?date=${date}`, [{ path: '/app/log', element: <LogPage /> }]);
    expect(await screen.findByText('From your phone')).toBeInTheDocument();
    expect(screen.getByText(/Resting heart rate 61 bpm · Active 420 kcal/)).toBeInTheDocument();
    const steps = screen.getByRole('textbox', { name: 'Steps' });
    await user.clear(steps);
    await user.type(steps, '9000');
    expect(screen.queryByText('From your phone')).not.toBeInTheDocument();
  });
});

describe('Join', () => {
  const info = { gymName: 'Iron Temple', branchName: 'Koramangala', branchCity: 'Bengaluru', acceptingRegistrations: true, unavailableReason: null };

  const fillForm = async (user: ReturnType<typeof userEvent.setup>) => {
    await user.type(await screen.findByLabelText('Full name'), 'Rahul Sharma');
    await user.type(screen.getByLabelText('Mobile number'), '9876543210');
    await user.type(screen.getByLabelText('Email'), 'rahul.sharma@example.com');
    await user.type(screen.getByLabelText('Password'), 'Str0ngPass!');
    await user.click(screen.getByRole('checkbox', { name: /I agree/ }));
  };

  it('highlights and focuses the consent checkbox on CONSENT_REQUIRED', async () => {
    const user = userEvent.setup();
    useServer((config) =>
      config.method === 'post'
        ? { status: 422, data: { success: false, errorCode: 'CONSENT_REQUIRED', fieldErrors: [{ field: 'healthDataConsent', message: 'Consent is required' }] } }
        : ok(info),
    );
    renderRoutes('/join/abc', [{ path: '/join/:branchQrToken', element: <JoinPage /> }]);
    await fillForm(user);
    await user.click(screen.getByRole('button', { name: 'Join Iron Temple' }));

    expect(await screen.findByText(/Tick this box to join/)).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: /I agree/ })).toHaveFocus();
  });

  it('goes to the pending page after joining', async () => {
    const user = userEvent.setup();
    const adapter = useServer((config) =>
      config.method === 'post'
        ? { status: 201, data: { success: true, data: { memberId: 118, status: 'PENDING', gymName: 'Iron Temple', branchName: 'Koramangala' } } }
        : ok(info),
    );
    const router = renderRoutes('/join/abc', [{ path: '/join/:branchQrToken', element: <JoinPage /> }]);
    await fillForm(user);
    await user.click(screen.getByRole('button', { name: 'Join Iron Temple' }));

    expect(await screen.findByText('Pending screen')).toBeInTheDocument();
    expect(router.state.location.search).toBe('?from=join');
    const post = adapter.mock.calls.find(([c]) => c.method === 'post')![0];
    expect(JSON.parse(post.data as string)).toMatchObject({ phone: '9876543210', healthDataConsent: true });
  });
});

describe('Progress', () => {
  const days = [
    { date: '2026-10-10', logged: false, steps: null, sleepMinutes: null, waterGlasses: null, caloriesBurned: 0, workoutMinutes: 0 },
    { date: '2026-10-11', logged: true, steps: 9000, sleepMinutes: 420, waterGlasses: 6, caloriesBurned: 520, workoutMinutes: 30 },
  ];

  it('turns days without a log into empty slots, not zero bars', () => {
    const rows = toChartRows(days as Parameters<typeof toChartRows>[0]);
    expect(rows[0]).toMatchObject({ logged: false, steps: null, sleepHours: null, water: null, kcal: null });
    expect(rows[1]).toMatchObject({ steps: 9000, sleepHours: 7, water: 6, kcal: 520 });
  });

  it('lists unlogged days as "Not logged" in the text fallback', async () => {
    signIn('MEMBER');
    useServer((config) =>
      config.url === '/me/progress'
        ? ok({
            range: 'week',
            days,
            averages: { loggedDays: 1, steps: 9000, sleepMinutes: 420, waterGlasses: 6, caloriesBurned: 520, workoutMinutes: 30 },
            goalDays: { steps: 1, sleep: 0, water: 0 },
            weights: [],
          })
        : ok({ stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 }),
    );
    renderRoutes('/app/progress', [{ path: '/app/progress', element: <ProgressPage /> }]);

    expect(await screen.findByText('Steps goal met on 1 of 1 logged day')).toBeInTheDocument();
    expect(screen.getByText('Not logged')).toBeInTheDocument();
  });
});
