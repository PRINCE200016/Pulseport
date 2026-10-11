import { useEffect } from 'react';
import { create } from 'zustand';

interface ChromeState {
  title: string | null;
  /** Detail pages: the top bar shows a back arrow to this route instead of the logo. */
  back: string | null;
  set: (title: string | null, back: string | null) => void;
}

const useChromeStore = create<ChromeState>((set) => ({
  title: null,
  back: null,
  set: (title, back) => set({ title, back }),
}));

export const useChromeTitle = () => useChromeStore((s) => s.title);
export const useChromeBack = () => useChromeStore((s) => s.back);

/**
 * A page sets the shell's top-bar title (and back target on detail pages). Without it the shell
 * shows the navigation label of the current area.
 */
export const usePageChrome = (title: string | null | undefined, back?: string) => {
  const setChrome = useChromeStore((s) => s.set);
  useEffect(() => {
    setChrome(title ?? null, back ?? null);
    return () => setChrome(null, null);
  }, [title, back, setChrome]);
};
