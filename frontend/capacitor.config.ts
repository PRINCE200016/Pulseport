import type { CapacitorConfig } from '@capacitor/cli';

/**
 * Android app (M7.12, D49, D55). The app opens the live member PWA, so the code, the /api/v1
 * rewrite and the session cookie are the same as in the browser; new releases need no app update.
 * CAP_SERVER_URL points a build at another deployment (e.g. a local network address for testing).
 */
const serverUrl = process.env.CAP_SERVER_URL ?? 'https://pulseport-rho.vercel.app';

const config: CapacitorConfig = {
  appId: 'com.pulseport.app',
  appName: 'PulsePort',
  webDir: 'dist',
  server: {
    url: `${serverUrl.replace(/\/$/, '')}/app`,
    cleartext: serverUrl.startsWith('http://'),
    androidScheme: 'https',
  },
  android: {
    allowMixedContent: false,
  },
};

export default config;
