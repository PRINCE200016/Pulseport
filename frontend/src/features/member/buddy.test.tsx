import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ReactElement } from 'react';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { BuddyPage } from './pages/BuddyPage';
import { BadgesPage } from './pages/BadgesPage';
import { HomePage } from './pages/HomePage';
import { LogPage } from './pages/LogPage';
import { editableDays } from './components/inputs';
import { proposalErrors } from './components/Buddy';
import { writeFlag } from './storage';

type Reply = { status: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply;

/** Answers API calls without a network, like member.test.tsx. */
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
const page = (items: unknown[]) => ok({ items, page: 0, size: 20, totalItems: items.length, totalPages: 1 });
const calls = (adapter: ReturnType<typeof useServer>, method: string, url: string) =>
  adapter.mock.calls.map(([c]) => c).filter((c) => c.method === method && c.url === url);

const renderAt = (path: string, routes: { path: string; element: ReactElement }[]) => {
  const router = createMemoryRouter([...routes, { path: '/app/log', element: <div>Log screen</div> }], { initialEntries: [path] });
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

const usage = { date: '2026-10-12', used: 6, limit: 20, remaining: 14, planEnabled: true, consentGiven: true };
const history = [
  { id: 2, sender: 'BUDDY', content: 'Shabash! Kal 9,200 steps.', createdAt: '2026-10-11T08:01:00Z' },
  { id: 1, sender: 'MEMBER', content: 'kal kitna chala?', createdAt: '2026-10-11T08:00:00Z' },
];

describe('Pulse Buddy chat', () => {
  beforeEach(() => signIn('MEMBER'));

  it('shows history oldest first, sends a message and shows the reply with the new count', async () => {
    const user = userEvent.setup();
    const adapter = useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok(usage);
      if (config.url === '/me/buddy/messages') return page(history);
      if (config.url === '/me/buddy/chat') return ok({ type: 'TEXT', reply: 'Badhiya! Aaj bhi chalo 💪', fallback: false, remainingToday: 13 });
      return { status: 404 };
    });
    renderAt('/app/buddy', [{ path: '/app/buddy', element: <BuddyPage /> }]);

    const first = await screen.findByText('kal kitna chala?');
    const second = screen.getByText('Shabash! Kal 9,200 steps.');
    expect(first.compareDocumentPosition(second) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getByText('14 of 20 messages left today')).toBeInTheDocument();

    await user.type(screen.getByRole('textbox', { name: 'Message to Pulsy' }), 'aaj kya karun?');
    await user.click(screen.getByRole('button', { name: 'Send message' }));

    expect(await screen.findByText('Badhiya! Aaj bhi chalo 💪', { selector: '.pp-chat-bubble__text' })).toBeInTheDocument();
    expect(screen.getByText('aaj kya karun?')).toBeInTheDocument();
    expect(screen.getByText('13 of 20 messages left today')).toBeInTheDocument();
    expect(JSON.parse(calls(adapter, 'post', '/me/buddy/chat')[0]!.data as string)).toEqual({ message: 'aaj kya karun?' });
  });

  it('disables chatting at the daily limit and offers the quick log', async () => {
    useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok({ ...usage, used: 20, remaining: 0 });
      if (config.url === '/me/buddy/messages') return page(history);
      return { status: 404 };
    });
    renderAt('/app/buddy', [{ path: '/app/buddy', element: <BuddyPage /> }]);

    expect(await screen.findByText('0 of 20 messages left today')).toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'Message to Pulsy' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Open quick log' })).toHaveAttribute('href', '/app/log');
  });

  it('switches to the limit state when the server answers AI_LIMIT_REACHED', async () => {
    const user = userEvent.setup();
    useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok(usage);
      if (config.url === '/me/buddy/messages') return page([]);
      if (config.url === '/me/buddy/chat') return { status: 429, data: { success: false, errorCode: 'AI_LIMIT_REACHED', message: 'Aaj ke liye thak gaya yaar 😅 Kal milte hain!' } };
      return { status: 404 };
    });
    renderAt('/app/buddy', [{ path: '/app/buddy', element: <BuddyPage /> }]);

    await user.type(await screen.findByRole('textbox', { name: 'Message to Pulsy' }), 'hi');
    await user.click(screen.getByRole('button', { name: 'Send message' }));
    expect(await screen.findByText('0 of 20 messages left today')).toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'Message to Pulsy' })).not.toBeInTheDocument();
    expect(screen.getByText('Aaj ke liye thak gaya yaar 😅 Kal milte hain!')).toBeInTheDocument();
  });

  it('asks for AI consent first and turns it on through settings', async () => {
    const user = userEvent.setup();
    let consent = false;
    const adapter = useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok({ ...usage, consentGiven: consent });
      if (config.url === '/me/settings') {
        consent = true;
        return ok({ buddyName: 'Pulsy', aiConsentAt: '2026-10-12T08:00:00Z' });
      }
      if (config.url === '/me/buddy/messages') return page([]);
      return { status: 404 };
    });
    renderAt('/app/buddy', [{ path: '/app/buddy', element: <BuddyPage /> }]);

    expect(await screen.findByText(/processed by Google Gemini/)).toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'Message to Pulsy' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Turn on Pulse Buddy' }));

    expect(await screen.findByRole('textbox', { name: 'Message to Pulsy' })).toBeInTheDocument();
    expect(JSON.parse(calls(adapter, 'put', '/me/settings')[0]!.data as string)).toEqual({ aiConsent: true });
  });

  it('shows a calm unavailable state when the plan has no Buddy', async () => {
    useServer((config) => (config.url === '/me/buddy/usage' ? ok({ ...usage, planEnabled: false, limit: 0, remaining: 0 }) : { status: 404 }));
    renderAt('/app/buddy', [{ path: '/app/buddy', element: <BuddyPage /> }]);
    expect(await screen.findByText(/isn't included in your gym's plan/)).toBeInTheDocument();
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
  });
});

describe('Buddy log proposal', () => {
  beforeEach(() => signIn('MEMBER'));

  it('flags out-of-range values', () => {
    const base = { steps: 6000, sleepHours: 7, water: 5, workouts: [{ minutes: 45 }] };
    expect(proposalErrors(base)).toEqual({ steps: false, sleep: false, water: false, workouts: [false] });
    expect(proposalErrors({ ...base, steps: 200000, water: 31, sleepHours: 25, workouts: [{ minutes: 0 }] })).toEqual({
      steps: true,
      sleep: true,
      water: true,
      workouts: [true],
    });
  });

  it('blocks saving out-of-range values, then saves through the normal log endpoints', async () => {
    const user = userEvent.setup();
    const date = '2026-10-12';
    const day = { date, steps: 3000, sleepStart: null, sleepEnd: null, sleepMinutes: 420, waterGlasses: 4, workouts: [], editable: true };
    const adapter = useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok(usage);
      if (config.url === '/me/buddy/messages') return page([]);
      if (config.url === '/me/buddy/chat')
        return ok({
          type: 'LOG_PROPOSAL',
          reply: 'Save kar doon?',
          proposal: { date, steps: 6000, workouts: [{ workoutTypeId: 3, name: 'Cardio', minutes: 45 }] },
          fallback: false,
          remainingToday: 13,
        });
      if (config.url === '/me/logs/daily') return ok(day);
      if (config.url === `/me/logs/daily/${date}`) return ok({ ...day, buddyReaction: 'Done! 🔥' });
      if (config.url === '/me/workouts') return ok({ id: 9, buddyReaction: 'Done! Streak 5 din 🔥' });
      return { status: 404 };
    });
    renderAt('/app/buddy', [{ path: '/app/buddy', element: <BuddyPage /> }]);

    await user.type(await screen.findByRole('textbox', { name: 'Message to Pulsy' }), 'aaj 6000 steps aur 45 min cardio');
    await user.click(screen.getByRole('button', { name: 'Send message' }));

    const card = (await screen.findByText('Save this?')).closest('.pp-proposal') as HTMLElement;
    const steps = within(card).getByRole('spinbutton', { name: 'Steps' });
    expect(steps).toHaveValue('6000');
    expect(within(card).getByRole('spinbutton', { name: 'Cardio' })).toHaveValue('45');

    await user.clear(steps);
    await user.type(steps, '200000');
    expect(steps).toHaveAttribute('aria-invalid', 'true');
    expect(within(card).getByRole('button', { name: 'Save log' })).toBeDisabled();
    expect(calls(adapter, 'put', `/me/logs/daily/${date}`)).toHaveLength(0);

    await user.clear(steps);
    await user.type(steps, '7000');
    await user.click(within(card).getByRole('button', { name: 'Save log' }));

    expect(await screen.findByText('Saved to your log')).toBeInTheDocument();
    // Merged with the day: the PUT replaces steps, sleep and water, so sleep and water are kept
    expect(JSON.parse(calls(adapter, 'put', `/me/logs/daily/${date}`)[0]!.data as string)).toEqual({ steps: 7000, sleepMinutes: 420, waterGlasses: 4 });
    expect(JSON.parse(calls(adapter, 'post', '/me/workouts')[0]!.data as string)).toEqual({ date, workoutTypeId: 3, durationMinutes: 45 });
  });

  it('opens the Log form on Edit in form without saving', async () => {
    const user = userEvent.setup();
    const adapter = useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok(usage);
      if (config.url === '/me/buddy/messages') return page([]);
      if (config.url === '/me/buddy/chat')
        return ok({ type: 'LOG_PROPOSAL', reply: 'Save?', proposal: { date: '2026-10-12', waterGlasses: 6 }, fallback: false, remainingToday: 13 });
      return { status: 404 };
    });
    const router = renderAt('/app/buddy', [{ path: '/app/buddy', element: <BuddyPage /> }]);

    await user.type(await screen.findByRole('textbox', { name: 'Message to Pulsy' }), '6 glass paani');
    await user.click(screen.getByRole('button', { name: 'Send message' }));
    await user.click(await screen.findByRole('button', { name: 'Edit in form' }));

    expect(await screen.findByText('Log screen')).toBeInTheDocument();
    expect(router.state.location.search).toBe('?date=2026-10-12');
    expect(router.state.location.state).toMatchObject({ proposal: { waterGlasses: 6 } });
    expect(adapter.mock.calls.some(([c]) => c.method === 'put')).toBe(false);
  });
});

describe('Log prefilled from a proposal', () => {
  beforeEach(() => signIn('MEMBER'));

  it('fills steps and water and lists sleep and workouts as a note', async () => {
    const date = editableDays()[6]!;
    useServer((config) => {
      if (config.url === '/me/logs/daily') return ok({ date, steps: 1000, waterGlasses: 2, workouts: [], editable: true });
      if (config.url === '/me/goals') return ok({ stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 });
      if (config.url === '/me/weights') return ok([]);
      return { status: 404 };
    });
    const proposal = { date, steps: 6500, waterGlasses: 5, sleepMinutes: 420, workouts: [{ workoutTypeId: 3, name: 'Cardio', minutes: 45 }] };
    const router = createMemoryRouter([{ path: '/app/log', element: <LogPage /> }], {
      initialEntries: [{ pathname: '/app/log', search: `?date=${date}`, state: { proposal } }],
    });
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <AntdApp>
          <RouterProvider router={router} />
        </AntdApp>
      </QueryClientProvider>,
    );

    expect(await screen.findByRole('textbox', { name: 'Steps' })).toHaveValue('6500');
    expect(screen.getByText('5')).toBeInTheDocument();
    expect(screen.getByText(/From your chat, add these below: 7 h 0 m sleep, Cardio 45 m/)).toBeInTheDocument();
  });
});

const home = {
  fullName: 'Rahul Sharma',
  date: '2026-10-11',
  today: { logged: false },
  goals: { stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 },
  healthDataConsent: true,
  membership: null,
  unreadNotifications: 0,
  streak: null as number | null,
  buddyMessage: null as string | null,
};

describe('member Home Phase 5', () => {
  beforeEach(() => {
    signIn('MEMBER');
    writeFlag('session', 'pp-pulse-filled', home.date);
  });

  it('hides the streak and the Buddy card while they are null', async () => {
    useServer((config) => (config.url === '/me/home' ? ok(home) : { status: 404 }));
    renderAt('/app', [{ path: '/app', element: <HomePage /> }]);
    expect(await screen.findByRole('heading', { level: 1 })).toHaveTextContent('Rahul');
    expect(screen.queryByRole('region', { name: 'Streak' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /Chat with/ })).not.toBeInTheDocument();
  });

  it('shows the streak trace and the Buddy card with the buddy name', async () => {
    const days = Array.from({ length: 30 }, (_, i) => ({ date: `2026-09-${String(i + 1).padStart(2, '0')}`, logged: i >= 25 }));
    useServer((config) => {
      if (config.url === '/me/home') return ok({ ...home, streak: 5, buddyMessage: 'Kal 9,200 steps! Aaj bhi waisa hi 💪' });
      if (config.url === '/me/profile') return ok({ buddyName: 'Sheru' });
      if (config.url === '/me/progress') return ok({ days });
      return { status: 404 };
    });
    renderAt('/app', [{ path: '/app', element: <HomePage /> }]);

    expect(await screen.findByText('Kal 9,200 steps! Aaj bhi waisa hi 💪')).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'Chat with Sheru' })).toHaveAttribute('href', '/app/buddy');
    expect(screen.getByText('5-day streak')).toBeInTheDocument();
    expect(await screen.findByRole('img', { name: 'Logged on 5 of the last 14 days' })).toBeInTheDocument();
  });
});

describe('Badges', () => {
  beforeEach(() => signIn('MEMBER'));

  it('shows earned badges with their date and locked ones with how to earn them', async () => {
    useServer((config) =>
      config.url === '/me/badges'
        ? ok({
            currentStreak: 3,
            longestStreak: 8,
            earned: [{ code: 'FIRST_LOG', title: 'First log', howToEarn: 'Log your first day.', earnedAt: '2026-10-01T06:00:00Z' }],
            locked: [{ code: 'STREAK_30', title: '30-day streak', howToEarn: 'Log 30 days in a row.' }],
          })
        : { status: 404 },
    );
    renderAt('/app/me/badges', [{ path: '/app/me/badges', element: <BadgesPage /> }]);

    expect(await screen.findByText('First log')).toBeInTheDocument();
    expect(screen.getByText(/^Earned /)).toBeInTheDocument();
    expect(screen.getByText('30-day streak')).toBeInTheDocument();
    expect(screen.getByText('Log 30 days in a row.')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByText('New badge earned: First log')).toBeInTheDocument());
  });
});
