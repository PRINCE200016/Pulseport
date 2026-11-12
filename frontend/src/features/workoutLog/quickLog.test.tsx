import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { App as AntdApp } from 'antd';
import { Route } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import { isoToday } from '../../utils/format';
import '../../i18n/strings/member';
import { addDays } from '../memberApp/game';
import { QuickLogSheet, WorkoutDraftSync } from './QuickLogSheet';
import { LogWorkoutCard } from './LogWorkoutCard';
import { readDrafts } from './api';

vi.setConfig({ testTimeout: 60_000 });

type Call = { method?: string; url?: string; body?: Record<string, unknown> };
const serve = (handler: (c: InternalAxiosRequestConfig) => unknown) => {
  const calls: Call[] = [];
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    calls.push({ method: config.method, url: config.url, body: config.data ? JSON.parse(String(config.data)) : undefined });
    const data = handler(config);
    if (data instanceof Error) throw data;
    return { status: 200, statusText: '', headers: {}, config, data: { success: true, data } };
  });
  return calls;
};
const today = isoToday();
const suggest = {
  date: today,
  alreadyLogged: null,
  durationMinutes: 60,
  suggestedParts: ['LEGS'],
  suggestedFrom: 'PLAN',
  planExercises: [{ exerciseId: 7, name: 'Squat', sets: 4, reps: '8-10' }],
  lastByExercise: [{ exerciseId: 7, sets: 5, reps: 5, weightKg: 60, date: addDays(today, -7) }],
};
const balance = { days: 30, sessions: 4, minutes: 200, minSessionsMet: true, parts: [{ bodyPart: 'LEGS', sessions: 1, minutes: 45, lastDate: addDays(today, -12), daysSince: 12, sharePercent: 20 }] };
const sheet = (props: Partial<Parameters<typeof QuickLogSheet>[0]> = {}) => (
  <Route path="/app" element={<AntdApp><QuickLogSheet open onClose={() => undefined} xp={40} {...props} /></AntdApp>} />
);

describe('post-workout quick log (D94)', () => {
  beforeEach(() => {
    signIn('MEMBER');
    localStorage.clear();
  });

  it('saves the prefilled parts, the visit time and one effort tap in three taps', async () => {
    const calls = serve((c) => (c.url === '/me/workouts/suggest' ? suggest : c.url === '/me/workouts/balance' ? balance : c.url === '/me/workouts' ? { id: 1 } : undefined));
    renderAt('/app', sheet());
    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByRole('button', { name: /Legs/ })).toHaveAttribute('aria-pressed', 'true');
    expect(within(dialog).getByRole('button', { name: '60 min' })).toHaveAttribute('aria-pressed', 'true');
    expect(within(dialog).getByText('From your punch-in')).toBeInTheDocument();
    fireEvent.click(within(dialog).getByRole('button', { name: /Core/ }));
    fireEvent.click(within(dialog).getByRole('button', { name: 'Hard' }));
    fireEvent.click(within(dialog).getByRole('button', { name: /Save workout/ }));
    await waitFor(() => expect(calls.some((c) => c.method === 'post')).toBe(true));
    expect(calls.find((c) => c.method === 'post')!.body).toEqual({ date: today, durationMinutes: 60, bodyParts: ['LEGS', 'CORE'], effort: 4, planDone: true });
    expect(await screen.findByText(/\+40 XP · Workout saved\. Legs: 12 days since last time\./)).toBeInTheDocument();
  });

  it('adds exercise details with "Same as last time" and a catalogue pick', async () => {
    const calls = serve((c) =>
      c.url === '/me/workouts/suggest' ? suggest
      : c.url === '/me/workouts/balance' ? balance
      : c.url === '/me/exercises' ? [{ id: 30, name: 'Plank', nameHi: 'प्लैंक', bodyPart: 'CORE' }]
      : c.url === '/me/workouts' ? { id: 2 }
      : undefined,
    );
    renderAt('/app', sheet());
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(await within(dialog).findByRole('button', { name: /Add details/ }));
    const squat = within(dialog).getByText('Squat').closest('li')!;
    fireEvent.click(within(squat).getByRole('button', { name: 'Same as last time' }));
    fireEvent.click(within(dialog).getByRole('button', { name: /🎯 Core/ }));
    fireEvent.click(await within(dialog).findByRole('button', { name: /Plank/ }));
    fireEvent.click(within(dialog).getByRole('button', { name: /Save workout/ }));
    await waitFor(() => expect(calls.some((c) => c.method === 'post')).toBe(true));
    expect(calls.find((c) => c.method === 'post')!.body!.exercises).toEqual([
      { exerciseId: 7, sets: 5, reps: 5, weightKg: 60 },
      { exerciseId: 30, sets: 3, reps: 10 },
    ]);
  });

  it('keeps the log on the phone when the network fails and sends it later', async () => {
    serve((c) => (c.url === '/me/workouts/suggest' ? suggest : c.url === '/me/workouts/balance' ? balance : c.url === '/me/workouts' ? new AxiosError('Network Error', 'ERR_NETWORK', c) : undefined));
    renderAt('/app', sheet());
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(await within(dialog).findByRole('button', { name: /Save workout/ }));
    expect(await screen.findByText(/Saved on this phone/)).toBeInTheDocument();
    expect(readDrafts()).toHaveLength(1);

    const calls = serve((c) => (c.url === '/me/workouts' ? { id: 3 } : undefined));
    render(
      <QueryClientProvider client={new QueryClient()}>
        <WorkoutDraftSync />
      </QueryClientProvider>,
    );
    await waitFor(() => expect(calls.filter((c) => c.method === 'post' && c.url === '/me/workouts')).toHaveLength(1));
    await waitFor(() => expect(readDrafts()).toHaveLength(0));
  });

  it("the Today card offers yesterday's visit when today is already logged", async () => {
    serve((c) => {
      if (c.url !== '/me/workouts/suggest') return undefined;
      const date = (c.params as { date: string }).date;
      return date === today ? { date, alreadyLogged: 9 } : date === addDays(today, -1) ? { date, alreadyLogged: null, durationMinutes: 50 } : { date, alreadyLogged: null };
    });
    renderAt('/app', <Route path="/app" element={<AntdApp><LogWorkoutCard /></AntdApp>} />);
    expect(await screen.findByRole('heading', { name: "Log yesterday's workout" })).toBeInTheDocument();
    expect(screen.getByText('You were at the gym 50 min. 3 taps to log it.')).toBeInTheDocument();
  });
});
