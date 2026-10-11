import { useCallback, useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';

/**
 * Filters, tabs, search text and the page number live in the URL so back, refresh and shared links
 * restore the view (Design.md 1.5). Changing anything but the page resets the page to 0.
 */
export const useUrlState = <K extends string>(keys: readonly K[]) => {
  const [params, setParams] = useSearchParams();

  const keyList = keys.join('|');
  const values = useMemo(
    () => Object.fromEntries(keyList.split('|').map((key) => [key, params.get(key) ?? ''])) as Record<K, string>,
    [params, keyList],
  );
  const page = Math.max(0, Number(params.get('page') ?? 0) || 0);

  const set = useCallback(
    (patch: Partial<Record<K | 'page', string | number | null>>) => {
      setParams(
        (prev) => {
          const next = new URLSearchParams(prev);
          for (const [key, value] of Object.entries(patch)) {
            if (value === null || value === undefined || value === '' || (key === 'page' && Number(value) === 0)) next.delete(key);
            else next.set(key, String(value));
          }
          if (!('page' in patch)) next.delete('page');
          return next;
        },
        { replace: true },
      );
    },
    [setParams],
  );

  return { values, page, set };
};

/** Debounced search input value (300 ms, Design.md 7.1). */
export { useDebouncedValue } from './useDebouncedValue';
