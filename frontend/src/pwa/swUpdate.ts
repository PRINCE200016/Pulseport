/**
 * Keeps installed copies of the app on the newest build (Bug B: a stale service worker kept serving
 * the old "PulsePort" screens). The new service worker activates at once (skipWaiting + clientsClaim);
 * these helpers decide when the open page reloads onto it and when to look for a new one.
 */

export const RELOAD_KEY = 'pp-sw-reload-at';
/** A second controller change within this gap does not reload again, so a bad deploy cannot loop. */
export const RELOAD_GAP_MS = 60_000;
/** Look for a new build on focus at most this often. */
export const UPDATE_GAP_MS = 30 * 60_000;

type Store = Pick<Storage, 'getItem' | 'setItem'>;

/**
 * Whether a controller change should reload the page. Never on the first install (the page had no
 * controller, so it already runs the newest files), and at most once per RELOAD_GAP_MS.
 */
export const shouldReload = (hadController: boolean, store: Store | null, now: number): boolean => {
  if (!hadController) return false;
  try {
    const last = Number(store?.getItem(RELOAD_KEY) ?? 0);
    if (last && now - last < RELOAD_GAP_MS) return false;
    store?.setItem(RELOAD_KEY, String(now));
  } catch {
    // Storage blocked: still reload; the in-page flag in the caller stops a second one
  }
  return true;
};

/** Returns a function that asks the browser for a new service worker, at most once per UPDATE_GAP_MS. */
export const throttledUpdate = (registration: Pick<ServiceWorkerRegistration, 'update'>, start: number, gap = UPDATE_GAP_MS) => {
  let last = start;
  return (now: number): boolean => {
    if (now - last < gap) return false;
    last = now;
    registration.update().catch(() => undefined);
    return true;
  };
};

const sessionStore = (): Store | null => {
  try {
    return window.sessionStorage;
  } catch {
    return null;
  }
};

/** Reloads once when a new service worker takes over a page that an older one was serving. */
export const reloadOnNewWorker = (container: ServiceWorkerContainer, reload: () => void = () => window.location.reload()) => {
  const hadController = !!container.controller;
  let reloading = false;
  container.addEventListener('controllerchange', () => {
    if (reloading || !shouldReload(hadController, sessionStore(), Date.now())) return;
    reloading = true;
    reload();
  });
};

/** Checks for a new build when the app comes back to the front (focus or visible), throttled. */
export const checkForUpdatesOnFocus = (registration: ServiceWorkerRegistration) => {
  const check = throttledUpdate(registration, Date.now());
  const onFront = () => {
    if (document.visibilityState === 'visible' && navigator.onLine !== false) check(Date.now());
  };
  document.addEventListener('visibilitychange', onFront);
  window.addEventListener('focus', onFront);
};
