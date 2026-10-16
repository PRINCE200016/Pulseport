import { useEffect } from 'react';

let locks = 0;
let saved: { scrollY: number; style: string } | null = null;

/**
 * Locks the page behind a sheet (D46). `overflow: hidden` alone does not stop iOS Safari from
 * scrolling the page, so the body is pinned with `position: fixed` at the current offset and the
 * offset is restored on unlock. Nested locks are counted.
 */
export const useBodyScrollLock = (locked: boolean) => {
  useEffect(() => {
    if (!locked) return;
    const body = document.body;
    if (locks++ === 0) {
      const scrollY = window.scrollY;
      saved = { scrollY, style: body.getAttribute('style') ?? '' };
      body.style.position = 'fixed';
      body.style.top = `-${scrollY}px`;
      body.style.left = '0';
      body.style.right = '0';
      body.style.width = '100%';
      body.style.overflow = 'hidden';
    }
    return () => {
      if (--locks > 0 || !saved) return;
      const { scrollY, style } = saved;
      saved = null;
      if (style) body.setAttribute('style', style);
      else body.removeAttribute('style');
      window.scrollTo(0, scrollY);
    };
  }, [locked]);
};
