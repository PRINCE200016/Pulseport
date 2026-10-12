import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ReactElement } from 'react';
import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import '../../i18n/strings/member';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { BuddyPage } from './pages/BuddyPage';
import { HomePage } from './pages/HomePage';
import { writeFlag } from './storage';

type Reply = { status: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply;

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
const fail = (status: number, errorCode: string, message: string): Reply => ({ status, data: { success: false, errorCode, message } });

const renderAt = (path: string, element: ReactElement) => {
  const router = createMemoryRouter(
    [
      { path, element },
      { path: '/app/log', element: <div>Quick log screen</div> },
    ],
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
};

const usage = (over: object = {}) => ({
  aiEnabled: true,
  consentGiven: true,
  used: 6,
  limit: 20,
  remaining: 14,
  maxMessageChars: 1000,
  buddyName: 'Pulsy',
  buddyLanguage: 'HINGLISH',
  ...over,
});
const emptyHistory = ok({ items: [], nextBefore: null });
const body = (config: InternalAxiosRequestConfig) => (typeof config.data === 'string' ? JSON.parse(config.data) : config.data);

describe('Pulse Buddy chat', () => {
  beforeEach(() => {
    cleanup();
    signIn('MEMBER');
  });

  it('sends a message, shows the reply and updates the usage meter', async () => {
    const server = useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok(usage());
      if (config.url === '/me/buddy/messages') return emptyHistory;
      if (config.url === '/me/buddy/chat')
        return ok({ type: 'TEXT', reply: 'Waah! Keep going, champ!', proposal: null, usage: usage({ used: 7, remaining: 13 }) });
      return { status: 404 };
    });
    renderAt('/app/buddy', <BuddyPage />);

    expect(await screen.findByText('14 of 20 messages left today')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: "Log today's workout" })).toBeInTheDocument(); // empty chat suggestions
    await userEvent.type(screen.getByRole('textbox', { name: 'Message to Pulsy' }), 'aaj mann nahi kar raha{Enter}');

    expect(await screen.findByText('Waah! Keep going, champ!')).toBeInTheDocument();
    expect(screen.getByText('aaj mann nahi kar raha')).toBeInTheDocument();
    expect(screen.getByText('13 of 20 messages left today')).toBeInTheDocument();
    const chat = server.mock.calls.find(([c]) => c.url === '/me/buddy/chat')![0];
    expect(body(chat)).toEqual({ message: 'aaj mann nahi kar raha' });
  });

  it('a proposal is saved only on Save log, through the normal log endpoints, merged into the day', async () => {
    const proposal = {
      date: '2026-10-11',
      steps: 6000,
      sleepMinutes: null,
      waterGlasses: null,
      workouts: [{ workoutTypeId: 3, name: 'Cardio', minutes: 45 }],
    };
    const server = useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok(usage());
      if (config.url === '/me/buddy/messages') return emptyHistory;
      if (config.url === '/me/buddy/chat') return ok({ type: 'LOG_PROPOSAL', reply: 'Save kar doon?', proposal, usage: usage() });
      if (config.url === '/me/logs/daily' && config.method === 'get')
        return ok({ date: '2026-10-11', steps: 2000, sleepMinutes: 420, waterGlasses: 5, sleepStart: null, sleepEnd: null });
      if (config.url === '/me/logs/daily/2026-10-11') return ok({ date: '2026-10-11', buddyReaction: null });
      if (config.url === '/me/workouts') return ok({ id: 9, buddyReaction: '45 min workout done! Body thank you bolegi 💪' });
      return { status: 404 };
    });
    renderAt('/app/buddy', <BuddyPage />);
    await userEvent.type(await screen.findByRole('textbox', { name: 'Message to Pulsy' }), '45 min cardio, 6000 steps{Enter}');

    expect(await screen.findByText('Save this?')).toBeInTheDocument();
    expect(server.mock.calls.some(([c]) => c.method === 'put' || c.url === '/me/workouts')).toBe(false);

    await userEvent.click(screen.getByRole('button', { name: 'Save log' }));
    expect(await screen.findByText('Saved to your log')).toBeInTheDocument();
    const put = server.mock.calls.find(([c]) => c.method === 'put')![0];
    expect(put.url).toBe('/me/logs/daily/2026-10-11');
    expect(body(put)).toEqual({ steps: 6000, waterGlasses: 5, sleepMinutes: 420 }); // other values of the day kept
    const workout = server.mock.calls.find(([c]) => c.url === '/me/workouts')![0];
    expect(body(workout)).toEqual({ date: '2026-10-11', workoutTypeId: 3, durationMinutes: 45 });
  });

  it('an out-of-range value blocks Save log', async () => {
    useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok(usage());
      if (config.url === '/me/buddy/messages') return emptyHistory;
      if (config.url === '/me/buddy/chat')
        return ok({ type: 'LOG_PROPOSAL', reply: 'Save?', proposal: { date: '2026-10-11', steps: 6000, workouts: [] }, usage: usage() });
      return { status: 404 };
    });
    renderAt('/app/buddy', <BuddyPage />);
    await userEvent.type(await screen.findByRole('textbox', { name: 'Message to Pulsy' }), '6000 steps{Enter}');
    const steps = await screen.findByRole('spinbutton');
    await userEvent.clear(steps);
    await userEvent.type(steps, '200000');
    expect(screen.getByRole('button', { name: 'Save log' })).toBeDisabled();
  });

  it('limit reached: the buddy limit message, input disabled and the quick log button', async () => {
    useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok(usage({ used: 19, remaining: 1 }));
      if (config.url === '/me/buddy/messages') return emptyHistory;
      if (config.url === '/me/buddy/chat') return fail(429, 'AI_LIMIT_REACHED', 'Aaj ke liye thak gaya yaar 😅 Quick log se save kar lo, kal milte hain!');
      return { status: 404 };
    });
    renderAt('/app/buddy', <BuddyPage />);
    await userEvent.type(await screen.findByRole('textbox', { name: 'Message to Pulsy' }), 'one more{Enter}');

    expect(await screen.findByText(/Aaj ke liye thak gaya yaar/)).toBeInTheDocument();
    expect(screen.getByText('0 of 20 messages left today')).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: 'Message to Pulsy' })).toBeDisabled();
    expect(screen.getByRole('link', { name: 'Open quick log' })).toHaveAttribute('href', '/app/log');
  });

  it('provider failure: the fallback reply offers quick log', async () => {
    useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok(usage());
      if (config.url === '/me/buddy/messages') return emptyHistory;
      if (config.url === '/me/buddy/chat')
        return ok({ type: 'FALLBACK', reply: 'Abhi soch nahi paa raha. Quick log se save kar lo?', proposal: null, usage: usage() });
      return { status: 404 };
    });
    renderAt('/app/buddy', <BuddyPage />);
    await userEvent.type(await screen.findByRole('textbox', { name: 'Message to Pulsy' }), 'hi{Enter}');
    expect(await screen.findByText(/Abhi soch nahi paa raha/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Open quick log' })).toBeInTheDocument();
  });

  it('without AI consent: the consent card names Gemini and turns Pulse Buddy on', async () => {
    let consent = false;
    const server = useServer((config) => {
      if (config.url === '/me/buddy/usage') return ok(usage({ consentGiven: consent }));
      if (config.url === '/me/buddy/messages') return emptyHistory;
      if (config.url === '/me/settings') {
        consent = true;
        return ok({ aiBuddyEnabled: true });
      }
      return { status: 404 };
    });
    renderAt('/app/buddy', <BuddyPage />);

    const card = (await screen.findByRole('heading', { name: 'Chat with Pulsy' })).closest('section')!;
    expect(within(card as HTMLElement).getByText(/Google's Gemini service/)).toBeInTheDocument();
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Turn on Pulse Buddy' }));

    expect(await screen.findByRole('textbox', { name: 'Message to Pulsy' })).toBeInTheDocument();
    const put = server.mock.calls.find(([c]) => c.url === '/me/settings')![0];
    expect(body(put)).toEqual({ aiConsent: true });
  });

  it("AI disabled for the gym: the info card, no chat", async () => {
    useServer((config) => (config.url === '/me/buddy/usage' ? ok(usage({ aiEnabled: false, limit: 0, remaining: 0 })) : { status: 404 }));
    renderAt('/app/buddy', <BuddyPage />);
    expect(await screen.findByText(/isn't included in your gym's plan/)).toBeInTheDocument();
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
  });
});

const home = {
  memberId: 118,
  fullName: 'Rahul Sharma',
  date: '2026-10-12',
  today: { logged: false, steps: null, sleepMinutes: null, waterGlasses: null, caloriesBurned: 0, workoutMinutes: 0 },
  goals: { stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 },
  healthDataConsent: true,
  membership: { state: 'ACTIVE', alert: false },
  unreadNotifications: 0,
  streak: 0,
  buddyName: 'Pulsy',
  buddyMessage: 'Good morning! Pulsy yahan hai, chalo aaj shuru karte hain ☀️',
};

describe('Pulsy greeting on Home', () => {
  beforeEach(() => {
    cleanup();
    signIn('MEMBER');
    window.localStorage.clear();
    writeFlag('session', 'pp-pulse-filled', home.date);
  });

  it('greets once per day, then shows the BuddyCard', async () => {
    useServer((config) => (config.url === '/me/home' ? ok(home) : { status: 404 }));
    renderAt('/app', <HomePage />);

    const sheet = await screen.findByRole('dialog');
    expect(within(sheet).getByText(home.buddyMessage)).toBeInTheDocument();
    expect(within(sheet).getByText('Pulsy says hi')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Chat with Pulsy' })).toHaveAttribute('href', '/app/buddy');

    cleanup();
    renderAt('/app', <HomePage />);
    expect(await screen.findByRole('link', { name: 'Chat with Pulsy' })).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('greets again on a new day', async () => {
    window.localStorage.setItem('pp-buddy-greeted', '2026-10-11');
    useServer((config) => (config.url === '/me/home' ? ok(home) : { status: 404 }));
    renderAt('/app', <HomePage />);
    expect(await screen.findByRole('dialog')).toBeInTheDocument();
    expect(window.localStorage.getItem('pp-buddy-greeted')).toBe('2026-10-12');
  });
});
