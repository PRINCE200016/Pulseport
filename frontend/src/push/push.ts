import { useEffect } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App as CapacitorApp } from '@capacitor/app';
import { Capacitor, type PluginListenerHandle } from '@capacitor/core';
import { PushNotifications } from '@capacitor/push-notifications';
import { http } from '../api/http';
import { navigateTo } from '../app/navigation';
import { useAuthStore } from '../store/authStore';
import { FIRST_PUSH_BUILD, PulsePush } from '../native/pulsePush';
import { readFlag, writeFlag } from '../features/member/storage';

/** GET /push/config (D85); newer than the generated API types. */
export type PushConfig = { webEnabled?: boolean; vapidPublicKey?: string | null; fcmEnabled?: boolean };
type Subscription = { kind: 'WEB' | 'FCM'; token: string; p256dh?: string; auth?: string };

/**
 * Notifications on this device (#16, D85): hidden (the server or this browser/app cannot do push),
 * oldApp (APK 1.2 and older), allowed (this device gets them), notAllowed (the button turns them on),
 * blocked (refused: only the browser or phone settings can change it).
 */
export type PushState = 'hidden' | 'oldApp' | 'allowed' | 'notAllowed' | 'blocked';

/** The FCM token this phone registered, so sign-out can remove it from the server. */
const FCM_TOKEN_KEY = 'pp-push-fcm-token';
export const pushKeys = { config: ['push', 'config'] as const, state: ['push', 'state'] as const };

const native = () => Capacitor.isNativePlatform();
const webSupported = () => 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;

const webSubscription = async () => {
  if (!webSupported()) return null;
  const registration = await navigator.serviceWorker.getRegistration();
  return (await registration?.pushManager.getSubscription()) ?? null;
};

const nativeBuild = async () => Number((await CapacitorApp.getInfo().catch(() => null))?.build ?? 0);

/** What this device can do now; asks nothing. */
export const pushState = async (config: PushConfig): Promise<PushState> => {
  if (native()) {
    if (!config.fcmEnabled) return 'hidden';
    if (!Capacitor.isPluginAvailable('PulsePush') || (await nativeBuild()) < FIRST_PUSH_BUILD) return 'oldApp';
    if (!(await PulsePush.isAvailable()).available) return 'hidden';
    const { receive } = await PushNotifications.checkPermissions();
    if (receive === 'denied') return 'blocked';
    return receive === 'granted' && readFlag('local', FCM_TOKEN_KEY) ? 'allowed' : 'notAllowed';
  }
  if (!webSupported() || !config.webEnabled || !config.vapidPublicKey) return 'hidden';
  if (Notification.permission === 'denied') return 'blocked';
  return Notification.permission === 'granted' && (await webSubscription()) ? 'allowed' : 'notAllowed';
};

const base64UrlToBytes = (value: string) => {
  const padded = (value + '='.repeat((4 - (value.length % 4)) % 4)).replace(/-/g, '+').replace(/_/g, '/');
  return Uint8Array.from(atob(padded), (c) => c.charCodeAt(0));
};

const save = (subscription: Subscription) => http.put('/push/subscriptions', subscription);

const subscribeWeb = async (config: PushConfig) => {
  if ((await Notification.requestPermission()) !== 'granted') return;
  const registration = await navigator.serviceWorker.ready;
  const subscription =
    (await registration.pushManager.getSubscription()) ??
    (await registration.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: base64UrlToBytes(config.vapidPublicKey!) }));
  const keys = subscription.toJSON().keys ?? {};
  await save({ kind: 'WEB', token: subscription.endpoint, p256dh: keys.p256dh, auth: keys.auth });
};

/** Registers with FCM and resolves with the token (the plugin reports it through events). */
const registerFcm = () =>
  new Promise<string>((resolve, reject) => {
    const handles: Promise<PluginListenerHandle>[] = [];
    const done = () => handles.forEach((h) => void h.then((x) => x.remove()));
    handles.push(
      PushNotifications.addListener('registration', ({ value }) => {
        done();
        resolve(value);
      }),
      PushNotifications.addListener('registrationError', ({ error }) => {
        done();
        reject(new Error(error));
      }),
    );
    PushNotifications.register().catch((error: unknown) => {
      done();
      reject(error instanceof Error ? error : new Error(String(error)));
    });
  });

const subscribeNative = async () => {
  if ((await PushNotifications.requestPermissions()).receive !== 'granted') return;
  const token = await registerFcm();
  await save({ kind: 'FCM', token });
  writeFlag('local', FCM_TOKEN_KEY, token);
};

/** The "Turn on notifications" tap: the real permission prompt, then the subscription. */
export const turnOnPush = (config: PushConfig) => (native() ? subscribeNative() : subscribeWeb(config));

/**
 * Sign-out (D85): removes this device's subscription from the server while the session still
 * works, then from the browser or FCM. Never blocks the sign-out.
 */
export const turnOffPushOnLogout = async () => {
  try {
    if (native()) {
      const token = readFlag('local', FCM_TOKEN_KEY);
      if (!token) return;
      writeFlag('local', FCM_TOKEN_KEY, '');
      await http.delete('/push/subscriptions', { kind: 'FCM', token }).catch(() => undefined);
      if (Capacitor.isPluginAvailable('PushNotifications')) await PushNotifications.unregister().catch(() => undefined);
      return;
    }
    const subscription = await webSubscription();
    if (!subscription) return;
    await http.delete('/push/subscriptions', { kind: 'WEB', token: subscription.endpoint }).catch(() => undefined);
    await subscription.unsubscribe().catch(() => undefined);
  } catch {
    // push is optional: sign-out goes on
  }
};

/** The push setting of this device, and the action that turns it on. */
export const usePush = () => {
  const client = useQueryClient();
  const config = useQuery({ queryKey: pushKeys.config, queryFn: () => http.get<PushConfig>('/push/config'), staleTime: 10 * 60_000 });
  const state = useQuery({
    queryKey: pushKeys.state,
    queryFn: () => pushState(config.data!),
    enabled: !!config.data,
    retry: false,
  });
  const turnOn = useMutation({
    mutationFn: () => turnOnPush(config.data!),
    onSettled: () => client.invalidateQueries({ queryKey: pushKeys.state }),
  });
  return {
    state: config.error || state.error ? ('hidden' as const) : state.data,
    loading: config.isLoading || state.isLoading,
    turnOn,
  };
};

/** In-app paths only: a link from a notification never leaves the app. */
export const safeLink = (link: unknown) => (typeof link === 'string' && link.startsWith('/') && !link.startsWith('//') ? link : null);

/**
 * Renders nothing. Inside the Android app it opens a tapped notification's link; once signed in, it
 * sends this device's existing subscription again (the server moves it to the current user and the
 * FCM token may have changed).
 */
export const PushBridge = () => {
  const signedIn = useAuthStore((s) => !!s.accessToken);
  useEffect(() => {
    if (!native() || !Capacitor.isPluginAvailable('PushNotifications')) return;
    let handle: PluginListenerHandle | undefined;
    let disposed = false;
    void PushNotifications.addListener('pushNotificationActionPerformed', ({ notification }) => {
      const link = safeLink((notification.data as { link?: unknown } | undefined)?.link);
      if (link) navigateTo(link);
    }).then((h) => {
      if (disposed) void h.remove();
      else handle = h;
    });
    return () => {
      disposed = true;
      void handle?.remove();
    };
  }, []);
  useEffect(() => {
    if (!signedIn) return;
    void (async () => {
      try {
        if (native()) {
          if (!readFlag('local', FCM_TOKEN_KEY) || !Capacitor.isPluginAvailable('PushNotifications')) return;
          if ((await PushNotifications.checkPermissions()).receive !== 'granted') return;
          const token = await registerFcm();
          await save({ kind: 'FCM', token });
          writeFlag('local', FCM_TOKEN_KEY, token);
          return;
        }
        if (!webSupported() || Notification.permission !== 'granted') return;
        const subscription = await webSubscription();
        const keys = subscription?.toJSON().keys;
        if (subscription && keys) await save({ kind: 'WEB', token: subscription.endpoint, p256dh: keys.p256dh, auth: keys.auth });
      } catch {
        // a failed refresh is retried on the next start
      }
    })();
  }, [signedIn]);
  return null;
};
