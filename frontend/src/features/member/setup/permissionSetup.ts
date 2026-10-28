import { useQuery, useQueryClient } from '@tanstack/react-query';
import { App as CapacitorApp } from '@capacitor/app';
import { Capacitor } from '@capacitor/core';
import { http } from '../../../api/http';
import type { CurrentAttendance } from '../../../api/attendance';
import { useHealthSyncStatus } from '../../../native/healthSync';
import { isNativeApp, PulseHealth } from '../../../native/pulseHealth';
import { punchKeys } from '../components/PunchCard';
import { readFlag, writeFlag } from '../storage';
import { usePush } from '../../../push/push';

/** Set once the member finished or skipped the setup on this device (permissions are per device). */
export const SETUP_DONE_KEY = 'pp-setup-done';
/** The member closed the "finish setup" banner on this device. */
export const SETUP_BANNER_KEY = 'pp-setup-banner-closed';

export const setupDone = () => readFlag('local', SETUP_DONE_KEY) === '1';
export const markSetupDone = () => writeFlag('local', SETUP_DONE_KEY, '1');

/** The first Android build whose manifest has the location permission (versionCode; APK 1.1 is 2). */
export const FIRST_LOCATION_BUILD = 3;

/**
 * allowed / notAllowed (the Allow button asks) / blocked (refused for good: only the browser or
 * phone settings can change it) / oldApp (this app version cannot use it at all).
 */
export type PermissionState = 'allowed' | 'notAllowed' | 'blocked' | 'oldApp';
export type SetupItem = { key: 'health' | 'location' | 'push'; state: PermissionState };

/** The location permission as the browser or WebView reports it, without asking. */
export const locationState = async (): Promise<PermissionState> => {
  if (Capacitor.isNativePlatform()) {
    const info = await CapacitorApp.getInfo().catch(() => null);
    if (info && Number(info.build) < FIRST_LOCATION_BUILD) return 'oldApp';
  }
  try {
    const status = await navigator.permissions.query({ name: 'geolocation' });
    return status.state === 'granted' ? 'allowed' : status.state === 'denied' ? 'blocked' : 'notAllowed';
  } catch {
    return 'notAllowed';
  }
};

const healthState = async (): Promise<PermissionState | null> => {
  const availability = await PulseHealth.isAvailable();
  if (!availability.available) return null;
  return (await PulseHealth.hasPermissions()).allGranted ? 'allowed' : 'notAllowed';
};

/**
 * The permissions that matter on this device (D75): health data in the Android app when Health
 * Connect is there and the gym has health sync; location only when the member's branch has a
 * punch-in area; notifications (#16, D85) when this browser or app version can get them. Nothing is
 * asked here; the setup screen asks.
 */
export const useSetupItems = () => {
  const client = useQueryClient();
  const native = isNativeApp();
  const sync = useHealthSyncStatus(native);
  const punch = useQuery({ queryKey: punchKeys.current, queryFn: () => http.get<CurrentAttendance>('/me/attendance/current') });
  const geofence = punch.data?.geofenceRequired === true;
  const healthOn = native && !!sync.data?.available;
  const health = useQuery({ queryKey: ['setup', 'health'], queryFn: healthState, enabled: healthOn, retry: false });
  const location = useQuery({ queryKey: ['setup', 'location'], queryFn: locationState, enabled: geofence, retry: false });
  const push = usePush();

  const items: SetupItem[] = [];
  if (healthOn && health.data) items.push({ key: 'health', state: health.data });
  if (geofence && location.data) items.push({ key: 'location', state: location.data });
  if (push.state && push.state !== 'hidden') items.push({ key: 'push', state: push.state });
  return {
    items,
    loading: punch.isLoading || (native && sync.isLoading) || (healthOn && health.isLoading) || (geofence && location.isLoading) || push.loading,
    /** Something a feature needs that the member can still allow here; notifications are optional, so no banner for them. */
    pending: items.some((i) => i.key !== 'push' && (i.state === 'notAllowed' || i.state === 'blocked')),
    refresh: () => client.invalidateQueries({ queryKey: ['setup'] }),
    push,
  };
};
