import { useEffect } from 'react';
import { useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query';
import { http, type Schemas } from '../api/http';
import { isNativeApp, PulseHealth } from './pulseHealth';

export type HealthSyncStatus = Schemas['HealthSyncStatusDto'];
/** A day and value the member typed themselves, which the sync left as it was (D74). */
export type KeptManual = { date: string; field: 'STEPS' | 'SLEEP' | 'WEIGHT' };
// keptManual (D74) is newer than docs/openapi.json
export type HealthSyncResult = Schemas['HealthSyncResultDto'] & { keptManual?: KeptManual[] | null };

export const healthSyncKey = ['me', 'health-sync'] as const;

/** Days read from the phone on each sync: the 7-day edit window (D18). */
export const SYNC_DAYS = 7;
/** The app syncs on open and when it comes back to the front, at most this often. */
const RESUME_GAP_MS = 15 * 60 * 1000;

export const useHealthSyncStatus = (enabled = true) =>
  useQuery({ queryKey: healthSyncKey, queryFn: () => http.get<HealthSyncStatus>('/me/health-sync'), enabled, staleTime: 60_000 });

/** Reads the last 7 days from Health Connect and sends them with the member's session (M7.12). */
export const syncFromPhone = async (client: QueryClient) => {
  const { days } = await PulseHealth.readDays({ days: SYNC_DAYS });
  const result = days.length ? await http.post<HealthSyncResult>('/me/health-sync', { source: 'HEALTH_CONNECT', days }) : undefined;
  // Home, the day log, progress and streaks may have changed
  void client.invalidateQueries({ queryKey: ['me'] });
  return result;
};

let lastSync = 0;

/**
 * Inside the Android app with sync on: syncs when the app opens and when it returns to the front
 * (the hourly background job covers the rest). Quiet: failures wait for the next time.
 */
export const useHealthSyncOnOpen = () => {
  const native = isNativeApp();
  const client = useQueryClient();
  const status = useHealthSyncStatus(native);
  const on = native && !!status.data?.available && !!status.data?.enabled;
  useEffect(() => {
    if (!on) return;
    const run = () => {
      if (document.visibilityState !== 'visible' || Date.now() - lastSync < RESUME_GAP_MS) return;
      lastSync = Date.now();
      void PulseHealth.hasPermissions()
        .then((p) => (p.allGranted ? syncFromPhone(client) : undefined))
        .catch(() => {
          lastSync = 0;
        });
    };
    run();
    document.addEventListener('visibilitychange', run);
    return () => document.removeEventListener('visibilitychange', run);
  }, [on, client]);
};
