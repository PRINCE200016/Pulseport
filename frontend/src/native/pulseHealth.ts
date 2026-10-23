import { Capacitor, registerPlugin } from '@capacitor/core';
import type { Schemas } from '../api/http';

/** A day as Health Connect reports it, in the shape POST /me/health-sync takes (dates in the phone's timezone). */
export type HealthDay = Schemas['HealthSyncDay'];

export type HealthAvailability = { available: boolean; reason?: 'NOT_INSTALLED' | 'UPDATE_REQUIRED' | 'NOT_SUPPORTED' };
export type HealthPermissions = { allGranted: boolean; granted: string[] };

/**
 * The native PulseHealth plugin of the Android app (M7.12, D49, D55; android/…/PulseHealthPlugin.kt).
 * Not present in the browser: check {@link isNativeApp} first.
 */
export interface PulseHealthPlugin {
  /** Whether Health Connect is installed and usable on this phone. */
  isAvailable(): Promise<HealthAvailability>;
  /** Steps, sleep, resting heart rate, active calories, exercise and weight: read permissions already given. */
  hasPermissions(): Promise<HealthPermissions>;
  /** Shows the Health Connect permission screen. */
  requestPermissions(): Promise<HealthPermissions>;
  /** Daily totals for today and the days before it (1 to 7), oldest first. */
  readDays(options: { days: number }): Promise<{ days: HealthDay[] }>;
  /**
   * Starts (enabled) or stops the hourly background sync. The job reads the last 7 days and posts
   * them to {baseUrl}/api/v1/device/health-sync with the X-Device-Token header; a 401 stops it.
   */
  setBackgroundSync(options: { enabled: boolean; token?: string; baseUrl?: string }): Promise<void>;
  /** Opens Health Connect (to install it, or to change permissions). */
  openHealthConnect(): Promise<void>;
}

export const PulseHealth = registerPlugin<PulseHealthPlugin>('PulseHealth');

/** True inside the Android app, where Health Connect can be read. */
export const isNativeApp = () => Capacitor.isNativePlatform() && Capacitor.isPluginAvailable('PulseHealth');
