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
import { JourneyScreen } from './JourneyScreen';
import { LogScreen } from './LogScreen';
import { addDays } from './game';
import MeHubPage from '../member/pages/MeHubPage';

vi.setConfig({ testTimeout: 60_000 });

type Call = { method?: string; url?: string; body?: unknown };
const serve = (handler: (c: InternalAxiosRequestConfig) => unknown) => {
  const calls: Call[] = [];
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    calls.push({ method: config.method, url: config.url, body: config.data ? JSON.parse(String(config.data)) : undefined });
    return { status: 200, statusText: '', headers: {}, config, data: { success: true, data: handler(config) } };
  });
  return calls;
};
const wrap = (path: string, element: JSX.Element) => <Route path={path} element={<AntdApp>{element}</AntdApp>} />;
const today = isoToday();
const features = (list: string[]) => ({ id: 1, role: 'MEMBER', fullName: 'Isha Joshi', planFeatures: list });
const home = {
  fullName: 'Isha Joshi',
  date: today,
  goals: { stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 },
  today: { steps: 100, waterGlasses: 1 },
  streak: 2,
  buddyMessage: 'Good morning!',
  membership: { state: 'EXPIRING', alert: true, daysLeft: 5, paidUntil: addDays(today, 5), renewPlanName: 'Quarterly', renewPrice: 4000 },
  contact: { phone: '9876543210' },
};

describe('member app reachability (D93)', () => {
  beforeEach(() => {
    signIn('MEMBER');
    localStorage.setItem('pp-setup-done', '1');
    localStorage.setItem('pp-app-ui', '1');
  });

  it('Me groups every gym feature the plan includes', async () => {
    serve((c) =>
      c.url === '/me/profile' ? { fullName: 'Isha Joshi', memberCode: 'GYM1-M5' }
      : c.url === '/auth/me' ? features(['CLASSES', 'WORKOUT_PLANS'])
      : c.url === '/me/attendance' ? { attendanceEnabled: true, visits: { items: [], totalItems: 0 } }
      : c.url === '/me/home' ? home
      : undefined,
    );
    renderAt('/app/me', wrap('/app/me', <MeHubPage />));
    const gym = (await screen.findByRole('heading', { name: 'My gym' })).closest('section')!;
    expect(within(gym).getByRole('link', { name: /Membership & receipts/ })).toHaveAttribute('href', '/app/me/membership');
    expect(within(gym).getByRole('link', { name: /Classes/ })).toHaveAttribute('href', '/app/classes');
    expect(await within(gym).findByRole('link', { name: /Gym visits/ })).toHaveAttribute('href', '/app/me/attendance');
    expect(within(gym).getByRole('link', { name: /Announcements/ })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Diet plan/ })).toHaveAttribute('href', '/app/plan?kind=DIET');
    expect(screen.getByRole('link', { name: /Goals/ })).toHaveAttribute('href', '/app/me/goals');
    expect(screen.getByRole('link', { name: /Progress charts/ })).toHaveAttribute('href', '/app/progress');
    expect(screen.getByRole('link', { name: /Weekly recap/ })).toHaveAttribute('href', '/app/progress#weekly');
    expect(screen.getByRole('link', { name: /Chat with Pulsy/ })).toHaveAttribute('href', '/app/buddy');
    // REFERRALS is not on this gym's plan
    expect(screen.queryByRole('link', { name: /Invite friends/ })).not.toBeInTheDocument();
  });

  it('Today shows the renewal nudge, books the next class, links Pulsy and the recap', async () => {
    const soon = new Date(Date.now() + 2 * 3600_000);
    const date = `${soon.getFullYear()}-${String(soon.getMonth() + 1).padStart(2, '0')}-${String(soon.getDate()).padStart(2, '0')}`;
    const time = `${String(soon.getHours()).padStart(2, '0')}:${String(soon.getMinutes()).padStart(2, '0')}`;
    const calls = serve((c) =>
      c.url === '/me/home' ? home
      : c.url === '/auth/me' ? features(['CLASSES'])
      : c.url === '/me/classes' ? [{ classId: 3, name: 'Zumba', date, startTime: time, trainerName: 'Neha', capacity: 20, booked: 4 }]
      : c.url === '/me/classes/3/book' ? { id: 9, status: 'BOOKED' }
      : c.url === '/me/weekly-recap' ? { content: 'You walked 40k steps this week.' }
      : c.url === '/me/game' ? { level: 2, streakDays: 2 }
      : c.url === '/me/plans' ? []
      : c.url === '/me/attendance/current' ? { reason: 'FEATURE_OFF' }
      : undefined,
    );
    renderAt('/app', wrap('/app', <TodayScreen />));
    expect(await screen.findByRole('link', { name: 'Chat with Pulsy: Good morning!' })).toHaveAttribute('href', '/app/buddy');
    expect(await screen.findByText(/Quarterly/)).toBeInTheDocument();
    const next = (await screen.findByRole('heading', { name: 'Next class' })).closest('section')!;
    expect(within(next).getByText('Zumba')).toBeInTheDocument();
    expect(within(next).getByRole('link', { name: 'All classes' })).toHaveAttribute('href', '/app/classes');
    fireEvent.click(within(next).getByRole('button', { name: 'Book' }));
    await waitFor(() => expect(calls.some((c) => c.method === 'post' && c.url === '/me/classes/3/book')).toBe(true));
    expect((await screen.findByText('You walked 40k steps this week.')).closest('a')).toHaveAttribute('href', '/app/progress#weekly');
  });

  it('Journey switches to the diet plan and says when a plan starts', async () => {
    const plan = { id: 1, kind: 'WORKOUT', name: 'Split', todayDay: null, startDate: addDays(today, 3), workout: { days: [{ name: 'Push', exercises: [] }, { name: 'Pull', exercises: [] }] } };
    const diet = { id: 2, kind: 'DIET', name: 'Veg', diet: { meals: [{ name: 'Breakfast', time: '08:00', items: ['Oats'] }] } };
    serve((c) => (c.url === '/me/plans' ? [plan, diet] : c.url === '/me/game' ? { streakDays: 1 } : undefined));
    renderAt('/app/journey', wrap('/app/journey', <JourneyScreen />));
    expect(await screen.findByRole('heading', { name: /Your plan starts on/ })).toBeInTheDocument();
    expect(screen.getByText('2 workout days are waiting for you.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Diet' }));
    expect(await screen.findByText('Oats')).toBeInTheDocument();
  });

  it('Log offers the whole edit window of seven days', async () => {
    serve((c) => (c.url === '/me/logs/daily' ? { date: today, editable: true } : c.url === '/me/goals' ? { stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 } : c.url === '/me/weights' ? [] : undefined));
    renderAt('/app/log', wrap('/app/log', <LogScreen />));
    const days = await screen.findByRole('group', { name: 'Day to log' });
    expect(within(days).getAllByRole('button')).toHaveLength(7);
  });
});
