import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { App as AntdApp } from 'antd';
import { type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import '../../i18n/strings/member';
import SetupPage from './setup/SetupPage';
import { SetupBanner } from './setup/SetupBanner';
import { SETUP_BANNER_KEY, SETUP_DONE_KEY } from './setup/permissionSetup';

vi.setConfig({ testTimeout: 45_000 });

const device = vi.hoisted(() => ({ native: false, build: '3' }));
vi.mock('@capacitor/core', async (actual) => {
  const real = await actual<typeof import('@capacitor/core')>();
  return { ...real, Capacitor: { ...real.Capacitor, isNativePlatform: () => device.native } };
});
vi.mock('@capacitor/app', () => ({ App: { getInfo: async () => ({ build: device.build, version: '1.x' }), addListener: vi.fn() } }));
const health = vi.hoisted(() => ({ isAvailable: vi.fn(), hasPermissions: vi.fn(), requestPermissions: vi.fn() }));
vi.mock('../../native/pulseHealth', () => ({ PulseHealth: health, isNativeApp: () => device.native }));

const serve = (geofenceRequired: boolean, healthSync = false) => {
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const data = config.url === '/me/attendance/current' ? { punchInAllowed: true, autoOutMinutes: 180, geofenceRequired } : { available: healthSync };
    return { status: 200, statusText: '', headers: {}, config, data: { success: true, data } };
  });
};

const permission = (state: PermissionState) => {
  const query = vi.fn(async () => ({ state }));
  Object.defineProperty(navigator, 'permissions', { value: { query }, configurable: true });
  return query;
};
const geolocation = () => {
  const getCurrentPosition = vi.fn((ok: PositionCallback) => ok({ coords: { latitude: 1, longitude: 2, accuracy: 10 } } as GeolocationPosition));
  Object.defineProperty(navigator, 'geolocation', { value: { getCurrentPosition }, configurable: true });
  return getCurrentPosition;
};

const routes = (
  <>
    <Route path="/app" element={<AntdApp><SetupBanner /><p>Home</p></AntdApp>} />
    <Route path="/app/setup" element={<AntdApp><SetupPage /></AntdApp>} />
  </>
);

describe('app permission setup (D75)', () => {
  beforeEach(() => {
    signIn('MEMBER');
    localStorage.clear();
    device.native = false;
    device.build = '3';
  });

  it('asks for location only for a branch with a punch-in area, then shows it allowed', async () => {
    serve(true);
    permission('prompt');
    const locate = geolocation();
    renderAt('/app/setup', routes);

    const card = (await screen.findByRole('heading', { name: 'Location' }, { timeout: 15_000 })).closest('li')!;
    expect(within(card).getByText('Not allowed')).toBeInTheDocument();
    expect(within(card).getByText(/checked once and never saved/)).toBeInTheDocument();
    permission('granted');
    fireEvent.click(within(card).getByRole('button', { name: 'Allow' }));
    expect(await within(card).findByText('Allowed')).toBeInTheDocument();
    expect(locate).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('heading', { name: 'Health data' })).not.toBeInTheDocument();
  });

  it('gives the settings steps instead of a dead button when location is blocked', async () => {
    serve(true);
    permission('denied');
    renderAt('/app/setup', routes);
    const card = (await screen.findByRole('heading', { name: 'Location' }, { timeout: 15_000 })).closest('li')!;
    expect(within(card).getByText('Blocked')).toBeInTheDocument();
    expect(within(card).getByText(/open Site settings, set Location to Allow/)).toBeInTheDocument();
    expect(within(card).queryByRole('button', { name: 'Allow' })).not.toBeInTheDocument();
  });

  it('points APK 1.1, which has no location permission, to the QR', async () => {
    device.native = true;
    device.build = '2';
    serve(true);
    renderAt('/app/setup', routes);
    const card = (await screen.findByRole('heading', { name: 'Location' }, { timeout: 15_000 })).closest('li')!;
    expect(within(card).getByText(/Punch in with the check-in QR at the desk/)).toBeInTheDocument();
    expect(within(card).queryByRole('button', { name: 'Allow' })).not.toBeInTheDocument();
  });

  it('in the Android app asks for health data with the real Health Connect screen', async () => {
    device.native = true;
    serve(false, true);
    health.isAvailable.mockResolvedValue({ available: true });
    health.hasPermissions.mockResolvedValue({ allGranted: false, granted: [] });
    health.requestPermissions.mockImplementation(async () => {
      health.hasPermissions.mockResolvedValue({ allGranted: true, granted: ['x'] });
      return { allGranted: true, granted: ['x'] };
    });
    renderAt('/app/setup', routes);
    const card = (await screen.findByRole('heading', { name: 'Health data' }, { timeout: 15_000 })).closest('li')!;
    fireEvent.click(within(card).getByRole('button', { name: 'Allow' }));
    expect(await within(card).findByText('Allowed')).toBeInTheDocument();
    expect(health.requestPermissions).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('heading', { name: 'Location' })).not.toBeInTheDocument();
  });

  it('has nothing to set up without a punch-in area or Health Connect, and Continue is always there', async () => {
    serve(false);
    renderAt('/app/setup', routes);
    expect(await screen.findByText('Nothing to set up on this device.', {}, { timeout: 15_000 })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Continue' }));
    expect(await screen.findByText('Home')).toBeInTheDocument();
    expect(localStorage.getItem(SETUP_DONE_KEY)).toBe('1');
  });

  it('opens the setup once from Home, then only a banner that can be closed', async () => {
    serve(true);
    permission('prompt');
    renderAt('/app', routes);
    expect(await screen.findByRole('heading', { name: 'Location' }, { timeout: 15_000 })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Not now' }));

    const banner = await screen.findByRole('link', { name: 'Finish setup for punch-in' });
    expect(banner).toHaveAttribute('href', '/app/setup');
    fireEvent.click(screen.getByRole('button', { name: 'Close' }));
    await waitFor(() => expect(screen.queryByRole('link', { name: /Finish setup/ })).not.toBeInTheDocument());
    expect(localStorage.getItem(SETUP_BANNER_KEY)).toBe('1');
  });

  it('turns on notifications from their card (#16, D85)', async () => {
    const saved: unknown[] = [];
    apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
      if (config.method === 'put') saved.push(JSON.parse(String(config.data)));
      const data =
        config.url === '/push/config'
          ? { webEnabled: true, vapidPublicKey: 'BEl6Zm9v', fcmEnabled: false }
          : config.url === '/me/attendance/current'
            ? { punchInAllowed: true, autoOutMinutes: 180, geofenceRequired: false }
            : null;
      return { status: 200, statusText: '', headers: {}, config, data: { success: true, data } };
    });
    const sub = { endpoint: 'https://push.example/1', toJSON: () => ({ keys: { p256dh: 'p', auth: 'a' } }) };
    let current: typeof sub | null = null;
    const pushManager = { getSubscription: async () => current, subscribe: async () => (current = sub) };
    Object.defineProperty(navigator, 'serviceWorker', { value: { getRegistration: async () => ({ pushManager }), ready: Promise.resolve({ pushManager }) }, configurable: true });
    const Notification = Object.assign(function Notification() {}, { permission: 'default', requestPermission: async () => (Notification.permission = 'granted') });
    vi.stubGlobal('Notification', Notification);
    vi.stubGlobal('PushManager', function PushManager() {});
    try {
      renderAt('/app/setup', routes);
      const card = (await screen.findByRole('heading', { name: 'Notifications' }, { timeout: 15_000 })).closest('li')!;
      expect(within(card).getByText('Not allowed')).toBeInTheDocument();
      fireEvent.click(within(card).getByRole('button', { name: 'Turn on notifications' }));
      expect(await within(card).findByText('Allowed')).toBeInTheDocument();
      expect(saved).toEqual([{ kind: 'WEB', token: 'https://push.example/1', p256dh: 'p', auth: 'a' }]);
    } finally {
      vi.unstubAllGlobals();
    }
  });
});
