import { useEffect, useState } from 'react';
import { readFlag, writeFlag } from './storage';

interface InstallPromptEvent extends Event {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>;
}

// Imported by main.tsx so the prompt is captured even when it fires before the member area loads
let deferred: InstallPromptEvent | null = null;
const listeners = new Set<() => void>();
if (typeof window !== 'undefined') {
  window.addEventListener('beforeinstallprompt', (event) => {
    event.preventDefault();
    deferred = event as InstallPromptEvent;
    listeners.forEach((fn) => fn());
  });
  window.addEventListener('appinstalled', () => {
    deferred = null;
    listeners.forEach((fn) => fn());
  });
}

export const isStandalone = () =>
  typeof window !== 'undefined' &&
  (window.matchMedia?.('(display-mode: standalone)').matches || (navigator as { standalone?: boolean }).standalone === true);

export const isIos = () => typeof navigator !== 'undefined' && /iphone|ipad|ipod/i.test(navigator.userAgent);

/**
 * PWA install (Design.md 10). `native` is true when the browser offers its own prompt; otherwise
 * the screen shows platform instructions.
 */
export const useInstallPrompt = () => {
  const [, rerender] = useState(0);
  useEffect(() => {
    const fn = () => rerender((n) => n + 1);
    listeners.add(fn);
    return () => void listeners.delete(fn);
  }, []);
  return {
    installed: isStandalone(),
    native: !!deferred,
    prompt: async () => {
      if (!deferred) return false;
      const event = deferred;
      deferred = null;
      await event.prompt();
      return (await event.userChoice).outcome === 'accepted';
    },
  };
};

const VISITS = 'pp-home-visits';
const SNOOZED = 'pp-install-snoozed';
const THIRTY_DAYS = 30 * 24 * 60 * 60 * 1000;

/** Counts Home visits; the install hint shows from the 3rd, then not again for 30 days once dismissed. */
export const useHomeInstallHint = () => {
  const [show, setShow] = useState(false);
  useEffect(() => {
    const visits = Number(readFlag('local', VISITS) ?? 0) + 1;
    writeFlag('local', VISITS, String(visits));
    const snoozedAt = Number(readFlag('local', SNOOZED) ?? 0);
    setShow(visits >= 3 && !isStandalone() && Date.now() - snoozedAt > THIRTY_DAYS);
  }, []);
  return {
    show,
    dismiss: () => {
      writeFlag('local', SNOOZED, String(Date.now()));
      setShow(false);
    },
  };
};
