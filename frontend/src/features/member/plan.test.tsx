import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import { App as AntdApp } from 'antd';
import { Route } from 'react-router-dom';
import { type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import '../../i18n/strings/member';
import PlanPage from './pages/PlanPage';

vi.setConfig({ testTimeout: 45_000 });

const serve = (handler: (c: InternalAxiosRequestConfig) => unknown) => {
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => ({ status: 200, statusText: '', headers: {}, config, data: { success: true, data: handler(config) } }));
};

const workout = {
  id: 1,
  kind: 'WORKOUT',
  name: 'Beginner split',
  startDate: '2026-10-01',
  todayDay: 1,
  assignedByName: 'Neha',
  workout: {
    days: [
      { name: 'Push', exercises: [{ name: 'Bench press', sets: 4, reps: '8-10', restSeconds: 90 }] },
      { name: 'Pull', exercises: [{ name: 'Rows', sets: 3, reps: '12', note: 'Squeeze at the top' }] },
    ],
  },
};
const diet = { id: 2, kind: 'DIET', name: 'Veg 1800', startDate: '2026-10-01', diet: { meals: [{ name: 'Breakfast', time: '08:00', items: ['Oats', 'Milk'] }] } };

describe('member plan (M7.7)', () => {
  beforeEach(() => signIn('MEMBER'));

  it("opens today's workout day and switches to the diet", async () => {
    serve((c) => (c.url === '/me/plans' ? [diet, workout] : undefined));
    renderAt('/app/plan', <Route path="/app/plan" element={<PlanPage />} />);
    expect(await screen.findByText('Beginner split')).toBeInTheDocument();
    const today = screen.getByText('Today').closest('details')!;
    expect(today).toHaveAttribute('open');
    expect(today).toHaveTextContent('Day 2 · Pull');
    expect(screen.getByText('3 × 12')).toBeInTheDocument();
    expect(screen.getByText('4 × 8-10 · 90 s rest')).toBeInTheDocument();

    fireEvent.click(screen.getByText('Diet'));
    expect(await screen.findByText('Veg 1800')).toBeInTheDocument();
    expect(screen.getByText('Oats')).toBeInTheDocument();
    expect(screen.getByText('08:00')).toBeInTheDocument();
  });

  it('says so when there is no plan', async () => {
    serve(() => []);
    renderAt('/app/plan', <Route path="/app/plan" element={<PlanPage />} />);
    expect(await screen.findByText('No plan yet')).toBeInTheDocument();
  });

  it("ticks today's workout done and can undo it (#11, D78)", async () => {
    const calls: string[] = [];
    apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
      if (config.url === '/me/plans/workout/done') calls.push(config.method!);
      const data = config.url === '/me/plans' ? [{ ...workout, doneToday: false }] : { date: '2026-10-28', dayIndex: 1 };
      return { status: 200, statusText: '', headers: {}, config, data: { success: true, data } };
    });
    renderAt('/app/plan', <Route path="/app/plan" element={<AntdApp><PlanPage /></AntdApp>} />);
    fireEvent.click(await screen.findByRole('button', { name: /Today's workout done/ }));
    expect(await screen.findByText('Workout done today')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Undo' }));
    expect(await screen.findByRole('button', { name: /Today's workout done/ })).toBeInTheDocument();
    await waitFor(() => expect(calls).toEqual(['put', 'delete']));
  });
});
