import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { App as AntdApp } from 'antd';
import { Route } from 'react-router-dom';
import { type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../../api/axios';
import { renderAt, signIn } from '../../../test/render';
import '../../../i18n/strings/member';
import { ReportPage, ReportsPage } from './ReportsPage';
import { NewReportCard } from './NewReportCard';

vi.setConfig({ testTimeout: 60_000 });

type Call = { method?: string; url?: string; params?: Record<string, unknown>; body?: unknown };
const serve = (handler: (c: InternalAxiosRequestConfig) => unknown) => {
  const calls: Call[] = [];
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    calls.push({ method: config.method, url: config.url, params: config.params, body: config.data ? JSON.parse(String(config.data)) : undefined });
    return { status: 200, statusText: '', headers: {}, config, data: { success: true, data: handler(config) } };
  });
  return calls;
};
const week = { id: 12, period: 'WEEK', periodStart: '2026-11-02', periodEnd: '2026-11-08', visitDays: 4, workoutSessions: 3, xpEarned: 260 };
const month = { id: 9, period: 'MONTH', periodStart: '2026-10-01', periodEnd: '2026-10-31', visitDays: 15, workoutSessions: 12, xpEarned: 900 };
const report = {
  ...week,
  stats: {
    visitDays: 4,
    previousVisitDays: 2,
    longestVisitStreak: 3,
    restDays: 3,
    daysInPeriod: 7,
    steps: { avg: 7421, goal: 8000 },
    sleep: { avgMinutes: 410 },
    water: { avgGlasses: 6.5 },
    workouts: { sessions: 3, minutes: 150, parts: [{ bodyPart: 'LEGS', sessions: 2 }] },
    xp: { earned: 260 },
  },
  content: { wentWell: 'You came 4 days.', mistakes: 'Water was low.', fixNext: 'Small steps.', actions: ['Drink 8 glasses', 'Sleep by 11', 'Train back'] },
};
const page = (items: unknown[]) => ({ items, page: 0, size: 30, totalItems: items.length, totalPages: 1 });
const wrap = (path: string, el: JSX.Element) => <Route path={path} element={<AntdApp>{el}</AntdApp>} />;

describe('member reports (D97)', () => {
  beforeEach(() => {
    signIn('MEMBER');
    localStorage.clear();
  });

  it('lists weekly and monthly reports, filters by period and saves the email setting', async () => {
    const calls = serve((c) =>
      c.url === '/me/reports' ? page((c.params as { period?: string }).period === 'MONTH' ? [month] : [week, month])
      : c.url === '/me/reports/settings' ? (c.method === 'put' ? { emailEnabled: false } : { emailEnabled: true })
      : undefined,
    );
    renderAt('/app/me/reports', wrap('/app/me/reports', <ReportsPage />));
    expect((await screen.findByText(/Week of/)).closest('a')).toHaveAttribute('href', '/app/me/reports/12');
    expect(screen.getByText(/4 gym days · 3 workouts · \+260 XP/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Monthly' }));
    await waitFor(() => expect(calls.some((c) => c.url === '/me/reports' && (c.params as { period?: string }).period === 'MONTH')).toBe(true));
    fireEvent.click(await screen.findByRole('switch', { name: /Email me my weekly and monthly report/ }));
    await waitFor(() => expect(calls.find((c) => c.method === 'put')?.body).toEqual({ emailEnabled: false }));
  });

  it('shows a report as a message from Pulsy with the numbers and three actions', async () => {
    serve((c) => (c.url === '/me/reports/12' ? report : undefined));
    renderAt('/app/me/reports/12', wrap('/app/me/reports/:id', <ReportPage />));
    expect(await screen.findByText(/Here's how your week went/)).toBeInTheDocument();
    expect(screen.getByText('4 of 7 days')).toBeInTheDocument();
    expect(screen.getByText(/2 more than before/)).toBeInTheDocument();
    expect(screen.getByText('7,421 steps a day')).toBeInTheDocument();
    expect(screen.getByText('3 sessions')).toBeInTheDocument();
    const fix = screen.getByRole('heading', { name: 'Fix next week' }).closest('section')!;
    expect(within(fix).getAllByRole('listitem')).toHaveLength(3);
    expect(screen.getByRole('button', { name: /Download PDF/ })).toBeInTheDocument();
    expect(localStorage.getItem('pp-report-seen')).toBe('12');
  });

  it('the new report card shows once and stays hidden after it is closed', async () => {
    serve((c) => (c.url === '/me/reports' ? page([week]) : undefined));
    const view = renderAt('/app', wrap('/app', <NewReportCard />));
    expect((await screen.findByText('Your weekly report is ready')).closest('a')).toHaveAttribute('href', '/app/me/reports/12');
    fireEvent.click(screen.getByRole('button', { name: 'Hide' }));
    expect(screen.queryByText('Your weekly report is ready')).not.toBeInTheDocument();
    view.unmount();
    renderAt('/app', wrap('/app', <NewReportCard />));
    await new Promise((r) => setTimeout(r, 300));
    expect(screen.queryByText('Your weekly report is ready')).not.toBeInTheDocument();
  });
});
