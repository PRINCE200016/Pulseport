import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { App as AntdApp } from 'antd';
import { type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import '../../i18n/strings/member';

// The Android app's native plugin, faked: these tests run "inside the app"
const native = vi.hoisted(() => ({
  isNative: true,
  plugin: {
    isAvailable: vi.fn(async () => ({ available: true })),
    hasPermissions: vi.fn(async () => ({ allGranted: true, granted: ['steps'] })),
    requestPermissions: vi.fn(async () => ({ allGranted: true, granted: ['steps', 'sleep'] })),
    readDays: vi.fn(async () => ({ days: [{ date: '2026-10-22', steps: 8421 }] })),
    setBackgroundSync: vi.fn(async () => undefined),
    openHealthConnect: vi.fn(async () => undefined),
  },
}));
vi.mock('../../native/pulseHealth', () => ({ isNativeApp: () => native.isNative, PulseHealth: native.plugin }));

const { PhoneSyncSection } = await import('./components/PhoneSync');

vi.setConfig({ testTimeout: 45_000 });

type Call = { method?: string; url?: string; data?: unknown };

const serve = (status: Record<string, unknown>, syncResult: Record<string, unknown> = { daysApplied: 1, stepsUpdated: 1 }) => {
  const calls: Call[] = [];
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    calls.push({ method: config.method, url: config.url, data: config.data ? JSON.parse(config.data as string) : undefined });
    let data: unknown = status;
    if (config.url === '/me/health-sync/device' && config.method === 'post') data = { token: 'secret-token', status: { ...status, enabled: true } };
    if (config.url === '/me/health-sync' && config.method === 'post') data = syncResult;
    return { status: 200, statusText: '', headers: {}, config, data: { success: true, data } };
  });
  return calls;
};

const renderSection = (consent = true) =>
  renderAt('/app/me/settings', <Route path="/app/me/settings" element={<AntdApp><PhoneSyncSection consent={consent} /></AntdApp>} />);

describe('Sync from phone (M7.12)', () => {
  beforeEach(() => {
    signIn('MEMBER');
    native.isNative = true;
    Object.values(native.plugin).forEach((fn) => fn.mockClear());
  });

  it('explains first, then asks Android, registers the phone, starts the background job and syncs', async () => {
    const calls = serve({ available: true, enabled: false });
    renderSection();
    fireEvent.click(await screen.findByRole('switch', { name: /Count steps and sleep automatically/ }));
    const dialog = await screen.findByRole('dialog', { name: 'Read your health data?' });
    expect(within(dialog).getByText('Resting heart rate')).toBeInTheDocument();
    expect(native.plugin.requestPermissions).not.toHaveBeenCalled();

    fireEvent.click(within(dialog).getByRole('button', { name: 'Continue' }));
    await waitFor(() => expect(native.plugin.setBackgroundSync).toHaveBeenCalledWith({ enabled: true, token: 'secret-token', baseUrl: window.location.origin }));
    expect(native.plugin.requestPermissions).toHaveBeenCalled();
    await waitFor(() => expect(calls.find((c) => c.method === 'post' && c.url === '/me/health-sync')?.data).toEqual({
      source: 'HEALTH_CONNECT',
      days: [{ date: '2026-10-22', steps: 8421 }],
    }));
  });

  it("after Sync now, says which of the member's own entries were kept (D74)", async () => {
    serve(
      { available: true, enabled: true, deviceName: 'Android phone', lastSyncAt: new Date().toISOString() },
      { daysApplied: 1, sleepUpdated: 0, keptManual: [{ date: '2026-10-26', field: 'SLEEP' }] },
    );
    renderSection();
    fireEvent.click(await screen.findByRole('button', { name: /Sync now/ }));
    expect(await screen.findByText(/You logged sleep yourself for .*26 Oct.*; your own entry is kept\./)).toBeInTheDocument();
  });

  it('turning it off revokes the phone and stops the job', async () => {
    const calls = serve({ available: true, enabled: true, deviceName: 'Android phone', lastSyncAt: new Date().toISOString() });
    renderSection();
    expect(await screen.findByText(/Android phone · Last synced/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('switch', { name: /Count steps and sleep automatically/ }));
    await waitFor(() => expect(native.plugin.setBackgroundSync).toHaveBeenCalledWith({ enabled: false }));
    expect(calls.some((c) => c.method === 'delete' && c.url === '/me/health-sync/device')).toBe(true);
  });

  it('in the browser it points to the Android app; without the plan feature it is hidden', async () => {
    native.isNative = false;
    serve({ available: true, enabled: false });
    renderSection();
    expect(await screen.findByText(/Install the SYNO Android app/)).toBeInTheDocument();
    expect(screen.queryByRole('switch')).not.toBeInTheDocument();
  });

  it('is hidden when the gym plan has no health sync', async () => {
    serve({ available: false, enabled: false });
    renderSection();
    await waitFor(() => expect(screen.queryByText('Sync from phone')).not.toBeInTheDocument());
    expect(native.plugin.isAvailable).not.toHaveBeenCalled();
  });
});
