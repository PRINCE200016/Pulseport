import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../api/axios';
import { pushState, safeLink, turnOffPushOnLogout, turnOnPush } from './push';

const device = vi.hoisted(() => ({ native: false, build: '4', plugins: ['PulsePush', 'PushNotifications'] as string[], firebase: true }));
vi.mock('@capacitor/core', async (actual) => {
  const real = await actual<typeof import('@capacitor/core')>();
  return {
    ...real,
    Capacitor: { ...real.Capacitor, isNativePlatform: () => device.native, isPluginAvailable: (name: string) => device.native && device.plugins.includes(name) },
  };
});
vi.mock('@capacitor/app', () => ({ App: { getInfo: async () => ({ build: device.build, version: '1.x' }) } }));
vi.mock('../native/pulsePush', () => ({ FIRST_PUSH_BUILD: 4, PulsePush: { isAvailable: async () => ({ available: device.firebase }) } }));
const fcm = vi.hoisted(() => {
  const listeners: Record<string, (value: unknown) => void> = {};
  return {
    listeners,
    receive: 'prompt' as string,
    checkPermissions: vi.fn(async () => ({ receive: fcm.receive })),
    requestPermissions: vi.fn(async () => ({ receive: 'granted' })),
    register: vi.fn(async () => listeners.registration?.({ value: 'fcm-token-1' })),
    unregister: vi.fn(async () => undefined),
    addListener: vi.fn(async (event: string, fn: (value: unknown) => void) => {
      listeners[event] = fn;
      return { remove: async () => undefined };
    }),
  };
});
vi.mock('@capacitor/push-notifications', () => ({ PushNotifications: fcm }));

const calls: { method?: string; url?: string; body?: unknown }[] = [];
const serve = () => {
  calls.length = 0;
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    calls.push({ method: config.method, url: config.url, body: config.data ? JSON.parse(String(config.data)) : undefined });
    return { status: 200, statusText: '', headers: {}, config, data: { success: true, data: null } };
  });
};

const WEB = { webEnabled: true, vapidPublicKey: 'BEl6Zm9v', fcmEnabled: true };
const subscription = {
  endpoint: 'https://push.example/abc',
  toJSON: () => ({ keys: { p256dh: 'key-p', auth: 'key-a' } }),
  unsubscribe: vi.fn(async () => true),
};
const browser = (permission: NotificationPermission, existing: typeof subscription | null) => {
  const pushManager = { getSubscription: vi.fn(async () => existing), subscribe: vi.fn(async () => subscription) };
  const registration = { pushManager };
  Object.defineProperty(navigator, 'serviceWorker', {
    value: { getRegistration: async () => registration, ready: Promise.resolve(registration) },
    configurable: true,
  });
  vi.stubGlobal('PushManager', function PushManager() {});
  const notification = Object.assign(function Notification() {}, { permission, requestPermission: vi.fn(async () => 'granted') });
  vi.stubGlobal('Notification', notification);
  return { pushManager, notification };
};

describe('web push (#16, D85)', () => {
  beforeEach(() => {
    device.native = false;
    localStorage.clear();
    serve();
  });
  afterEach(() => vi.unstubAllGlobals());

  it('is hidden without browser support or when the server has it off', async () => {
    expect(await pushState(WEB)).toBe('hidden'); // jsdom has no PushManager
    browser('default', null);
    expect(await pushState({ ...WEB, webEnabled: false })).toBe('hidden');
    expect(await pushState({ ...WEB, vapidPublicKey: undefined })).toBe('hidden');
  });

  it('tells allowed, not allowed and blocked apart', async () => {
    browser('default', null);
    expect(await pushState(WEB)).toBe('notAllowed');
    browser('denied', null);
    expect(await pushState(WEB)).toBe('blocked');
    browser('granted', subscription);
    expect(await pushState(WEB)).toBe('allowed');
  });

  it('subscribes after the permission and sends the subscription', async () => {
    const { pushManager, notification } = browser('default', null);
    await turnOnPush(WEB);
    expect(notification.requestPermission).toHaveBeenCalled();
    expect(pushManager.subscribe).toHaveBeenCalledWith(expect.objectContaining({ userVisibleOnly: true }));
    expect(calls).toEqual([
      { method: 'put', url: '/push/subscriptions', body: { kind: 'WEB', token: 'https://push.example/abc', p256dh: 'key-p', auth: 'key-a' } },
    ]);
  });

  it('removes the subscription on sign-out', async () => {
    browser('granted', subscription);
    await turnOffPushOnLogout();
    expect(calls).toEqual([{ method: 'delete', url: '/push/subscriptions', body: { kind: 'WEB', token: 'https://push.example/abc' } }]);
    expect(subscription.unsubscribe).toHaveBeenCalled();
  });
});

describe('app push through FCM (#16, D85)', () => {
  beforeEach(() => {
    device.native = true;
    device.build = '4';
    device.plugins = ['PulsePush', 'PushNotifications'];
    device.firebase = true;
    fcm.receive = 'prompt';
    localStorage.clear();
    serve();
  });

  it('asks old apps to update, and hides it without Firebase or when the server has it off', async () => {
    expect(await pushState({ fcmEnabled: false })).toBe('hidden');
    device.build = '3';
    expect(await pushState(WEB)).toBe('oldApp');
    device.build = '4';
    device.plugins = [];
    expect(await pushState(WEB)).toBe('oldApp');
    device.plugins = ['PulsePush', 'PushNotifications'];
    device.firebase = false;
    expect(await pushState(WEB)).toBe('hidden');
  });

  it('registers with FCM, sends the token, and deletes it on sign-out', async () => {
    expect(await pushState(WEB)).toBe('notAllowed');
    await turnOnPush(WEB);
    expect(calls).toEqual([{ method: 'put', url: '/push/subscriptions', body: { kind: 'FCM', token: 'fcm-token-1' } }]);
    fcm.receive = 'granted';
    expect(await pushState(WEB)).toBe('allowed');

    await turnOffPushOnLogout();
    expect(calls[1]).toEqual({ method: 'delete', url: '/push/subscriptions', body: { kind: 'FCM', token: 'fcm-token-1' } });
    expect(fcm.unregister).toHaveBeenCalled();
    expect(await pushState(WEB)).toBe('notAllowed');
  });

  it('shows the settings steps when notifications are refused', async () => {
    fcm.receive = 'denied';
    expect(await pushState(WEB)).toBe('blocked');
  });
});

describe('safeLink', () => {
  it('opens in-app paths only', () => {
    expect(safeLink('/app/classes')).toBe('/app/classes');
    expect(safeLink('//evil.example/x')).toBeNull();
    expect(safeLink('https://evil.example')).toBeNull();
    expect(safeLink(undefined)).toBeNull();
  });
});
