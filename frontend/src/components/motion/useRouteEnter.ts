import { useLayoutEffect, useRef } from 'react';
import { useLocation } from 'react-router-dom';

/**
 * Replays the page-enter animation (fade and 8 px rise, Design.md 5, D46) on the shell's main
 * element whenever the path changes, without remounting the page. Query-string changes (filters,
 * tabs, paging) do not animate.
 */
export const useRouteEnter = <T extends HTMLElement>() => {
  const ref = useRef<T>(null);
  const { pathname } = useLocation();
  useLayoutEffect(() => {
    const el = ref.current;
    if (!el) return;
    el.classList.remove('pp-route-enter');
    void el.offsetWidth; // restart the CSS animation
    el.classList.add('pp-route-enter');
  }, [pathname]);
  return ref;
};
