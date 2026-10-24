import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ReactElement } from 'react';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { BadgesPage } from './pages/BadgesPage';
import { ProgressPage } from './pages/ProgressPage';
import { MeHubPage } from './pages/MeHubPage';
import { FeatureTiles } from './components/FeatureTiles';
import { StreakTrace } from './components/StreakTrace';

type Handler = (config: InternalAxiosRequestConfig) => unknown;

/** Answers API calls without a network; undefined from the handler is a 404. */
const useServer = (handler: Handler) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const data = handler(config);
    const status = data === undefined ? 404 : 200;
    const response = { status, data: { success: status === 200, data }, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const renderAt = (path: string, route: string, element: ReactElement) => {
  const router = createMemoryRouter([{ path: route, element }], { initialEntries: [path] });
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

const page = <T,>(items: T[]) => ({ items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 });

beforeEach(() => {
  signIn('MEMBER');
  localStorage.clear();
});

describe('badges', () => {
  it('shows earned badges with their date and locked ones with how to earn them', async () => {
    useServer((c) =>
      c.url === '/me/badges'
        ? {
            currentStreak: 4,
            longestStreak: 9,
            earned: [{ code: 'FIRST_LOG', title: 'First log', howToEarn: 'Log your first day.', earnedAt: '2026-10-01T05:00:00Z' }],
            locked: [{ code: 'STREAK_7', title: '7-day streak', howToEarn: 'Log 7 days in a row.' }],
          }
        : undefined,
    );
    renderAt('/app/me/badges', '/app/me/badges', <BadgesPage />);

    const earned = await screen.findByRole('heading', { name: 'Earned (1)' });
    const earnedList = within(earned.closest('section')!).getByRole('list');
    expect(within(earnedList).getByText('First log')).toBeInTheDocument();
    expect(within(earnedList).getByText(/Earned .*1 Oct/)).toBeInTheDocument();
    expect(earnedList.querySelector('.pp-badge-tile--earned')).not.toBeNull();

    const locked = within(screen.getByRole('heading', { name: 'Still to earn' }).closest('section')!);
    expect(locked.getByText('7-day streak')).toBeInTheDocument();
    expect(locked.getByText('Log 7 days in a row.')).toBeInTheDocument();
    expect(screen.getByText('4 days')).toBeInTheDocument();
    expect(screen.getByText('9 days')).toBeInTheDocument();
    // first time seen: announced politely
    expect(screen.getByRole('status')).toHaveTextContent('New badge: First log');
  });
});

describe('weekly summary', () => {
  it('switches between this week and last week and keeps the choice in the URL', async () => {
    const summary = (week: string, loggedDays: number) => ({
      week,
      from: week === 'last' ? '2026-09-28' : '2026-10-05',
      to: week === 'last' ? '2026-10-04' : '2026-10-11',
      loggedDays,
      totalSteps: loggedDays * 7000,
      workouts: 2,
      workoutMinutes: 90,
      caloriesBurned: 1800,
      averages: {},
      goalDays: { steps: 1, sleep: 2, water: 0 },
      currentStreak: 3,
      longestStreak: 9,
    });
    const adapter = useServer((c) => {
      if (c.url === '/me/weekly-summary') return summary(c.params.week, c.params.week === 'last' ? 6 : 3);
      if (c.url === '/me/progress') return { range: 'week', days: [], averages: { loggedDays: 0 }, goalDays: {}, weights: [] };
      if (c.url === '/me/goals') return { stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 };
      return undefined;
    });
    const router = renderAt('/app/progress', '/app/progress', <ProgressPage />);

    expect(await screen.findByText('21,000')).toBeInTheDocument();
    expect(screen.getByText('Streak 3, best 9')).toBeInTheDocument();

    await userEvent.click(screen.getByText('Last week'));
    expect(await screen.findByText('42,000')).toBeInTheDocument();
    expect(router.state.location.search).toBe('?week=last');
    expect(adapter.mock.calls.some(([c]) => c.url === '/me/weekly-summary' && c.params.week === 'last')).toBe(true);
  });
});

describe('streak trace', () => {
  it('draws a peak per logged day and names the streak', () => {
    const { container } = render(<StreakTrace streak={5} days={[true, false, true, true, true, true, true]} />);
    expect(container.querySelectorAll('.pp-streak__peak')).toHaveLength(6);
    expect(screen.getByRole('img')).toHaveAccessibleName('Logged 6 of the last 7 days');
    expect(screen.getByText('5-day streak')).toBeInTheDocument();
  });

  it('invites a first log at zero', () => {
    render(<StreakTrace streak={0} />);
    expect(screen.getByText('Log today to start a streak')).toBeInTheDocument();
  });
});

describe('Home feature tiles and Me (D63)', () => {
  const profile = { fullName: 'Rahul Sharma', memberCode: 'GYM0007-M0042', gymName: 'Iron Temple', branchName: 'Baner', goals: null };

  it('shows the gym features as tiles and hides gym visits while the branch does not record attendance', async () => {
    useServer((c) => {
      if (c.url === '/me/profile') return profile;
      if (c.url === '/me/home') return { streak: 2, unreadNotifications: 0 };
      if (c.url === '/me/attendance') return { attendanceEnabled: false, visits: page([]) };
      return undefined;
    });
    renderAt('/app', '/app', <FeatureTiles />);
    expect(await screen.findByRole('link', { name: /Announcements.*News from your gym/ })).toHaveAttribute('href', '/app/me/announcements');
    expect(screen.getByRole('link', { name: /Badges.*Streaks and badges/ })).toHaveAttribute('href', '/app/me/badges');
    expect(screen.getByRole('link', { name: /Membership/ })).toHaveAttribute('href', '/app/me/membership');
    expect(screen.queryByRole('link', { name: /Your gym visits/ })).not.toBeInTheDocument();
  });

  it('shows gym visits when attendance is on', async () => {
    useServer((c) => {
      if (c.url === '/me/profile') return profile;
      if (c.url === '/me/home') return { streak: 0 };
      if (c.url === '/me/attendance') return { attendanceEnabled: true, visits: page([]) };
      return undefined;
    });
    renderAt('/app', '/app', <FeatureTiles />);
    expect(await screen.findByRole('link', { name: /Attendance.*Your gym visits/ })).toHaveAttribute('href', '/app/me/attendance');
  });

  it('keeps only the account on Me', async () => {
    useServer((c) => {
      if (c.url === '/me/profile') return profile;
      if (c.url === '/me/home') return { streak: 0, unreadNotifications: 3 };
      return undefined;
    });
    renderAt('/app/me', '/app/me', <MeHubPage />);
    expect(await screen.findByRole('link', { name: /Notifications.*3 unread/ })).toHaveAttribute('href', '/app/notifications');
    expect(screen.getByRole('link', { name: /Settings/ })).toHaveAttribute('href', '/app/me/settings');
    expect(screen.queryByRole('link', { name: /Announcements/ })).not.toBeInTheDocument();
  });
});
