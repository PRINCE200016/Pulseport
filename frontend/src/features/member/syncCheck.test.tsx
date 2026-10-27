import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import '../../i18n/i18n';
import '../../i18n/strings/member';
import { diagnose, SyncCheck } from './components/SyncCheck';

const health = vi.hoisted(() => ({
  hasPermissions: vi.fn(),
  requestPermissions: vi.fn(),
  readDays: vi.fn(),
  openHealthConnect: vi.fn(),
}));
vi.mock('../../native/pulseHealth', () => ({ PulseHealth: health, isNativeApp: () => true }));

const ALL = [
  'android.permission.health.READ_STEPS',
  'android.permission.health.READ_SLEEP',
  'android.permission.health.READ_RESTING_HEART_RATE',
  'android.permission.health.READ_ACTIVE_CALORIES_BURNED',
  'android.permission.health.READ_EXERCISE',
  'android.permission.health.READ_WEIGHT',
];
const week = (extra: object = {}) =>
  Array.from({ length: 7 }, (_, i) => ({ date: `2026-10-${String(21 + i).padStart(2, '0')}`, steps: 4000 + i, activeCalories: 200, ...extra }));

const renderCheck = () =>
  render(
    <QueryClientProvider client={new QueryClient()}>
      <SyncCheck />
    </QueryClientProvider>,
  );

describe('health sync check (D74)', () => {
  beforeEach(() => Object.values(health).forEach((f) => f.mockReset()));

  it('counts the days each type was found, and marks types that are not allowed', () => {
    const days = [{ date: '2026-10-26', steps: 5000, sleepMinutes: 420 }, { date: '2026-10-27', steps: 0, weightKg: 71.5 }];
    expect(diagnose(ALL.slice(0, 2), days)).toEqual([
      { key: 'steps', allowed: true, foundDays: 1 },
      { key: 'sleep', allowed: true, foundDays: 1 },
      { key: 'heartRate', allowed: false, foundDays: 0 },
      { key: 'calories', allowed: false, foundDays: 0 },
      { key: 'exercise', allowed: false, foundDays: 0 },
      { key: 'weight', allowed: false, foundDays: 1 },
    ]);
    expect(diagnose(ALL, null).every((r) => r.foundDays === null)).toBe(true);
  });

  it('explains that sleep is allowed but no app writes it to Health Connect', async () => {
    health.hasPermissions.mockResolvedValue({ allGranted: true, granted: ALL });
    health.readDays.mockResolvedValue({ days: week({ restingHeartRate: 62, exercises: [{ id: 'a', start: 'x', end: 'y' }], weightKg: 70 }) });
    renderCheck();
    fireEvent.click(screen.getByRole('button', { name: /Check what syncs/ }));

    const steps = (await screen.findByText('Steps')).closest('li')!;
    expect(within(steps).getByText(/Found on 7 of the last 7 days/)).toBeInTheDocument();
    const sleep = screen.getByText('Sleep').closest('li')!;
    expect(within(sleep).getByText(/Found on 0 of the last 7 days/)).toBeInTheDocument();
    expect(screen.getByText(/Nothing in Health Connect for: sleep\. Turn on Health Connect sync/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Open Health Connect' }));
    expect(health.openHealthConnect).toHaveBeenCalled();
    expect(screen.queryByRole('button', { name: 'Allow' })).not.toBeInTheDocument();
  });

  it('offers Allow when a permission is missing (the whole read then fails) and checks again', async () => {
    health.hasPermissions.mockResolvedValue({ allGranted: false, granted: ALL.filter((p) => !p.endsWith('READ_SLEEP')) });
    health.readDays.mockRejectedValueOnce(Object.assign(new Error('Health Connect permission missing'), { code: 'PERMISSION_DENIED' }));
    health.requestPermissions.mockResolvedValue({ allGranted: true, granted: ALL });
    renderCheck();
    fireEvent.click(screen.getByRole('button', { name: /Check what syncs/ }));

    const sleep = (await screen.findByText('Sleep')).closest('li')!;
    expect(within(sleep).getByText(/Not allowed/)).toBeInTheDocument();
    expect(within(screen.getByText('Steps').closest('li')!).getByText(/Allowed/)).toBeInTheDocument();
    expect(screen.getByText(/one permission is missing/)).toBeInTheDocument();

    health.hasPermissions.mockResolvedValue({ allGranted: true, granted: ALL });
    health.readDays.mockResolvedValue({ days: week({ sleepMinutes: 400, restingHeartRate: 60, exercises: [{ id: 'a', start: 'x', end: 'y' }], weightKg: 70 }) });
    fireEvent.click(screen.getByRole('button', { name: 'Allow' }));
    await waitFor(() => expect(health.requestPermissions).toHaveBeenCalled());
    expect(await screen.findByText('Everything is allowed and arriving from Health Connect.')).toBeInTheDocument();
  });
});
