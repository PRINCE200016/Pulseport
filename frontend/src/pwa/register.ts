import { registerSW } from 'virtual:pwa-register';
import { checkForUpdatesOnFocus, reloadOnNewWorker } from './swUpdate';

/** Registers the service worker as the page starts and keeps the open app on the newest build. */
export const registerServiceWorker = () => {
  if (!('serviceWorker' in navigator)) return;
  reloadOnNewWorker(navigator.serviceWorker);
  const updateSW = registerSW({
    immediate: true,
    // Only for a worker installed by another tab that is still waiting: let it take over
    onNeedRefresh: () => void updateSW(true),
    onRegisteredSW: (_url, registration) => {
      if (registration) checkForUpdatesOnFocus(registration);
    },
  });
};
