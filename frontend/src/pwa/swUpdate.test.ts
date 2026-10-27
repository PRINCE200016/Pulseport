import { describe, expect, it, vi } from 'vitest';
import { RELOAD_GAP_MS, RELOAD_KEY, UPDATE_GAP_MS, reloadOnNewWorker, shouldReload, throttledUpdate } from './swUpdate';

const memoryStore = () => {
  const map = new Map<string, string>();
  return { getItem: (k: string) => map.get(k) ?? null, setItem: (k: string, v: string) => void map.set(k, v) };
};

describe('service worker reload guard (Bug B)', () => {
  it('does not reload on the first install, when no older worker served the page', () => {
    expect(shouldReload(false, memoryStore(), 1_000)).toBe(false);
  });

  it('reloads once on a new worker, then not again within the gap, so it cannot loop', () => {
    const store = memoryStore();
    expect(shouldReload(true, store, 1_000)).toBe(true);
    expect(store.getItem(RELOAD_KEY)).toBe('1000');
    expect(shouldReload(true, store, 1_000 + RELOAD_GAP_MS - 1)).toBe(false);
    expect(shouldReload(true, store, 1_000 + RELOAD_GAP_MS)).toBe(true);
  });

  it('still reloads when storage is blocked', () => {
    const blocked = {
      getItem: () => {
        throw new Error('blocked');
      },
      setItem: () => undefined,
    };
    expect(shouldReload(true, blocked, 1_000)).toBe(true);
    expect(shouldReload(true, null, 1_000)).toBe(true);
  });

  it('reloads the page only once even if the controller changes twice', () => {
    sessionStorage.clear();
    const target = new EventTarget();
    const container = Object.assign(target, { controller: {} }) as unknown as ServiceWorkerContainer;
    const reload = vi.fn();
    reloadOnNewWorker(container, reload);
    target.dispatchEvent(new Event('controllerchange'));
    target.dispatchEvent(new Event('controllerchange'));
    expect(reload).toHaveBeenCalledTimes(1);
  });

  it('looks for a new build at most every 30 minutes', () => {
    const update = vi.fn().mockResolvedValue(undefined);
    const check = throttledUpdate({ update }, 0);
    expect(check(UPDATE_GAP_MS - 1)).toBe(false);
    expect(check(UPDATE_GAP_MS)).toBe(true);
    expect(check(UPDATE_GAP_MS + 1_000)).toBe(false);
    expect(update).toHaveBeenCalledTimes(1);
  });
});
