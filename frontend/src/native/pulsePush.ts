import { registerPlugin } from '@capacitor/core';

/**
 * The native PulsePush plugin of the Android app (#16; android/…/push/PulsePushPlugin.kt). The FCM
 * work is done by @capacitor/push-notifications; this only says whether the build has Firebase.
 * APK 1.2 and older have neither plugin: check Capacitor.isPluginAvailable first.
 */
export interface PulsePushPlugin {
  isAvailable(): Promise<{ available: boolean }>;
}

export const PulsePush = registerPlugin<PulsePushPlugin>('PulsePush');

/** The first Android build with push (versionCode; APK 1.3 is 4). */
export const FIRST_PUSH_BUILD = 4;
