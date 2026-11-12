import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import { BodyBalanceCard, TodayTryChip } from './BodyBalance';

vi.setConfig({ testTimeout: 60_000 });

const PARTS = ['CHEST', 'BACK', 'SHOULDERS', 'ARMS', 'LEGS', 'CORE', 'CARDIO', 'FLEXIBILITY'];
const parts = (sessions: Record<string, number>) =>
  PARTS.map((p) => ({ bodyPart: p, sessions: sessions[p] ?? 0, minutes: (sessions[p] ?? 0) * 45, daysSince: sessions[p] ? 3 : null, sharePercent: 0 }));
const met = { days: 30, sessions: 6, minutes: 270, minSessionsMet: true, parts: parts({ CHEST: 3, ARMS: 2, BACK: 1 }), missed: ['LEGS', 'CORE'], focus: { bodyPart: 'LEGS', reason: 'MISSED' }, suggestionKey: 'workoutBalance.focus.missed' };
const serve = (handler: (c: InternalAxiosRequestConfig) => unknown) => {
  const urls: { url?: string; params?: unknown }[] = [];
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    urls.push({ url: config.url, params: config.params });
    return { status: 200, statusText: '', headers: {}, config, data: { success: true, data: handler(config) } };
  });
  return urls;
};

describe('body balance (D95)', () => {
  beforeEach(() => signIn('MEMBER'));

  it('hides suggestions until three sessions are logged', async () => {
    serve(() => ({ days: 30, sessions: 1, minutes: 45, minSessionsMet: false, parts: parts({ LEGS: 1 }), missed: null, focus: null, suggestionKey: 'workoutBalance.logMore' }));
    renderAt('/app', <Route path="/app" element={<BodyBalanceCard />} />);
    expect(await screen.findByText('Log 2 more workouts to see your balance (it needs 3).')).toBeInTheDocument();
    expect(screen.queryByText(/Focus next/)).not.toBeInTheDocument();
  });

  it('shows the parts, the missing ones and what to focus on, for 7 or 30 days', async () => {
    const urls = serve(() => met);
    renderAt('/app', <Route path="/app" element={<BodyBalanceCard />} />);
    expect(await screen.findByText('Focus next: Legs.')).toBeInTheDocument();
    expect(screen.getByText('You have not trained it in the last 30 days.')).toBeInTheDocument();
    expect(screen.getByText('Missing:')).toBeInTheDocument();
    expect(screen.getAllByText('Not yet').length).toBeGreaterThan(0);
    fireEvent.click(screen.getByRole('button', { name: '7 days' }));
    await waitFor(() => expect(urls.some((u) => u.url === '/me/workouts/balance' && (u.params as { days: number }).days === 7)).toBe(true));
  });

  it('staff read the same card for a member, and Today suggests the focus part', async () => {
    const urls = serve(() => met);
    renderAt('/app', <Route path="/app" element={<><BodyBalanceCard memberId={42} /><TodayTryChip /></>} />);
    expect(await screen.findByText('Focus next: Legs.')).toBeInTheDocument();
    expect(urls.some((u) => u.url === '/manage/members/42/workouts/balance')).toBe(true);
    expect(await screen.findByText('Today try: Legs')).toBeInTheDocument();
  });
});
