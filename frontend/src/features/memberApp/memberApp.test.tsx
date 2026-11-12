import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { App as AntdApp } from 'antd';
import { Route } from 'react-router-dom';
import { type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import { isoToday } from '../../utils/format';
import '../../i18n/strings/member';
import './i18n';
import { TodayScreen } from './TodayScreen';
import { LogScreen } from './LogScreen';
import { JourneyScreen } from './JourneyScreen';
import { WorkoutPlayer } from './WorkoutPlayer';
import { StatsScreen } from './StatsScreen';
import { PunchedScreen } from './PunchedScreen';
import { addDays } from './game';

vi.setConfig({ testTimeout: 60_000 });

type Call = { method?: string; url?: string; body?: Record<string, unknown> };
const serve = (handler: (c: InternalAxiosRequestConfig) => unknown) => {
  const calls: Call[] = [];
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    calls.push({
      method: config.method,
      url: config.url,
      body: config.data ? JSON.parse(String(config.data)) : undefined,
    });
    return {
      status: 200,
      statusText: '',
      headers: {},
      config,
      data: { success: true, data: handler(config) },
    };
  });
  return calls;
};

const today = isoToday();
const home = {
  fullName: 'Isha Joshi',
  gymName: 'Iron Temple',
  branchName: 'Kothrud',
  date: today,
  goals: { stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 },
  today: { logged: true, steps: 9531, waterGlasses: 5, workoutMinutes: 18 },
  streak: 12,
  buddyMessage: 'Steps goal smashed!',
  unreadNotifications: 2,
};
const game = {
  level: 7,
  xp: 2240,
  levelStartXp: 2100,
  nextLevelXp: 2800,
  weekXp: 420,
  todayXp: 30,
  streakDays: 12,
  stats: {
    strength: 64,
    stamina: 71,
    consistency: 86,
    recovery: 40,
    hydration: 62,
  },
};
const plan = {
  id: 1,
  kind: 'WORKOUT',
  name: 'Beginner split',
  todayDay: 2,
  doneToday: false,
  workout: {
    days: [
      { name: 'Legs', exercises: [{ name: 'Squat', sets: 3, reps: '10' }] },
      { name: 'Pull', exercises: [{ name: 'Rows', sets: 3, reps: '12' }] },
      {
        name: 'Push',
        exercises: [
          { name: 'Bench press', sets: 2, reps: '8', restSeconds: 60 },
          { name: 'Shoulder press', sets: 1, reps: '10' },
        ],
      },
      {
        name: 'Cardio',
        exercises: [{ name: 'Bike', sets: 1, reps: '20 min' }],
      },
    ],
  },
};
const wrap = (path: string, element: JSX.Element) => <Route path={path} element={<AntdApp>{element}</AntdApp>} />;

describe('member app v3 (APK)', () => {
  beforeEach(() => {
    signIn('MEMBER');
    localStorage.setItem('pp-setup-done', '1');
    sessionStorage.clear();
  });

  it('Today shows level, streak and rings, and a slide (keyboard) punches in and opens the reward screen', async () => {
    const calls = serve((c) =>
      c.url === '/me/home'
        ? home
        : c.url === '/me/game'
          ? game
          : c.url === '/me/plans'
            ? [plan]
            : c.url === '/me/attendance/current'
              ? { punchInAllowed: true, autoOutMinutes: 180 }
              : c.url === '/me/attendance/punch-in'
                ? { id: 9, checkInAt: new Date().toISOString() }
                : undefined,
    );
    renderAt(
      '/app',
      <>
        {wrap('/app', <TodayScreen />)}
        {wrap('/app/punched', <PunchedScreen />)}
      </>,
    );
    expect(await screen.findByText(/Hi Isha/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Level 7: see your stats' })).toBeInTheDocument();
    expect(screen.getByRole('img', { name: '12-day streak' })).toBeInTheDocument();
    expect(screen.getByText('9,531')).toBeInTheDocument();
    expect(screen.getByText('Steps goal smashed!')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Push/ })).toHaveAttribute('href', '/app/workout');

    // A keyboard or screen-reader activation of the knob (click with detail 0) confirms
    fireEvent.click(await screen.findByRole('button', { name: 'Slide to punch in' }));
    expect(await screen.findByText(/You're in!/)).toBeInTheDocument();
    expect(calls.some((c) => c.method === 'post' && c.url === '/me/attendance/punch-in')).toBe(true);
    expect(screen.getByRole('link', { name: /Start Push/ })).toHaveAttribute('href', '/app/workout');
  });

  it('a finger tap on the knob does not punch in', async () => {
    const calls = serve((c) =>
      c.url === '/me/home'
        ? home
        : c.url === '/me/game'
          ? game
          : c.url === '/me/plans'
            ? []
            : c.url === '/me/attendance/current'
              ? { punchInAllowed: true }
              : undefined,
    );
    renderAt('/app', wrap('/app', <TodayScreen />));
    fireEvent.click(await screen.findByRole('button', { name: 'Slide to punch in' }), { detail: 1 });
    await new Promise((r) => setTimeout(r, 50));
    expect(calls.some((c) => c.url === '/me/attendance/punch-in')).toBe(false);
  });

  it('Log saves taps without typing and keeps every value, including mood (D88)', async () => {
    const calls = serve((c) =>
      c.url === '/me/logs/daily'
        ? {
            date: today,
            steps: 4000,
            waterGlasses: 7,
            mood: null,
            editable: true,
          }
        : c.url === '/me/goals'
          ? { stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 }
          : c.url === '/me/weights'
            ? []
            : c.method === 'put'
              ? { ...JSON.parse(String(c.data)), date: today, editable: true }
              : undefined,
    );
    renderAt('/app/log', wrap('/app/log', <LogScreen />));
    fireEvent.click(await screen.findByRole('button', { name: '8 glasses' }));
    expect(await screen.findByText('+20 XP', { selector: '.pp-app-pop' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Good' }));
    fireEvent.click(screen.getByRole('button', { name: '+2k' }));
    await waitFor(() => expect(calls.filter((c) => c.method === 'put')).toHaveLength(1), { timeout: 5000 });
    const put = calls.find((c) => c.method === 'put')!;
    expect(put.url).toBe(`/me/logs/daily/${today}`);
    expect(put.body).toEqual({
      steps: 6000,
      sleepStart: null,
      sleepEnd: null,
      waterGlasses: 8,
      mood: 4,
    });
  });

  it('Journey marks done and missed days from the completion and starts today', async () => {
    serve((c) =>
      c.url === '/me/plans'
        ? [plan]
        : c.url === '/me/plans/workout/completion'
          ? { hasPlan: true, doneDates: [addDays(today, -2)] }
          : c.url === '/me/game'
            ? game
            : undefined,
    );
    renderAt('/app/journey', wrap('/app/journey', <JourneyScreen />));
    expect(await screen.findByRole('img', { name: 'Day 1 · Legs: done' })).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Day 2 · Pull: missed' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: "Day 3 · Push: start today's workout" })).toHaveAttribute('href', '/app/workout');
    expect(screen.getByRole('img', { name: 'Day 4 · Cardio: later' })).toBeInTheDocument();
  });

  it('Workout player ticks sets, rests, moves on and finishes into the quick log (D94)', async () => {
    const calls = serve((c) =>
      c.url === '/me/plans' ? [plan]
      : c.url === '/me/workouts/suggest' ? { date: today, suggestedParts: ['CHEST', 'SHOULDERS'], suggestedFrom: 'PLAN', planExercises: [{ exerciseId: 11, name: 'Bench press', sets: 2, reps: '8' }, { exerciseId: 12, name: 'Shoulder press', sets: 1, reps: '10' }], lastByExercise: [] }
      : c.url === '/me/workouts/balance' ? { days: 30, sessions: 0, minutes: 0, minSessionsMet: false, parts: [] }
      : c.url === '/me/workouts' ? { id: 5 }
      : undefined,
    );
    renderAt(
      '/app/workout',
      <>
        {wrap('/app/workout', <WorkoutPlayer />)}
        {wrap('/app', <p>Today screen</p>)}
      </>,
    );
    expect(await screen.findByRole('heading', { name: 'Bench press' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Set 1 done/ }));
    expect(screen.getByRole('timer')).toHaveTextContent('Rest');
    fireEvent.click(screen.getByRole('button', { name: /Set 2 done/ }));
    fireEvent.click(screen.getByRole('button', { name: /Next exercise/ }));
    expect(screen.getByRole('heading', { name: 'Shoulder press' })).toBeInTheDocument();
    fireEvent.click(
      within(screen.getByRole('group', { name: 'Sets' })).getByRole('button', {
        name: /Set 1/,
      }),
    );
    fireEvent.click(screen.getByRole('button', { name: /Finish workout/ }));
    const sheet = await screen.findByRole('dialog');
    // Prefilled from the player: both exercises with the sets done here, and the plan tick on
    expect(await within(sheet).findByText('Bench press')).toBeInTheDocument();
    fireEvent.click(within(sheet).getByRole('button', { name: /Save workout/ }));
    expect(await screen.findByText('Today screen')).toBeInTheDocument();
    const post = calls.find((c) => c.method === 'post' && c.url === '/me/workouts')!;
    expect(post.body).toMatchObject({
      date: today,
      bodyParts: ['CHEST', 'SHOULDERS'],
      planDone: true,
      exercises: [
        { exerciseId: 11, sets: 2, reps: 8, weightKg: 10 },
        { exerciseId: 12, sets: 1, reps: 10, weightKg: 10 },
      ],
    });
    expect(calls.some((c) => c.url === '/me/plans/workout/done')).toBe(false);
  });

  it('Stats shows the rank, the five stats and a tip for the weakest one', async () => {
    serve((c) =>
      c.url === '/me/game'
        ? game
        : c.url === '/me/badges'
          ? {
              earned: [{ code: 'STREAK_7', title: '7-day streak' }],
              locked: [{ code: 'WORKOUT_20', title: '20 workouts' }],
            }
          : undefined,
    );
    renderAt('/app/stats', wrap('/app/stats', <StatsScreen />));
    expect(await screen.findByText('Iron Warrior')).toBeInTheDocument();
    expect(screen.getByText('Recovery: 40')).toBeInTheDocument();
    expect(screen.getByText(/Recovery is your weakest stat/)).toBeInTheDocument();
    expect(screen.getByText('2,240 / 2,800 XP · 560 to level 8')).toBeInTheDocument();
    expect(await screen.findByText('7-day streak')).toBeInTheDocument();
    expect(screen.queryByText(/coin/i)).not.toBeInTheDocument();
  });
});
