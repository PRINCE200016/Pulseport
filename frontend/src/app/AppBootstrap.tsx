import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react';
import { SplashScreen, WakingUpScreen } from '../components/WakingUpScreen';
import { HEALTH_BACKOFF_MS, pingHealth, restoreSession } from './bootstrap';
import { navigateTo } from './navigation';

const SHOW_WAKING_AFTER_MS = 3000;
// The free instance needs 2-4 minutes to boot (DEPLOYMENT.md): keep retrying that long, and say
// "still waking up" after 30 s so the wait is explained
const SLOW_AFTER_MS = 30000;
const GIVE_UP_AFTER_MS = 240000;

type Phase = 'splash' | 'waking' | 'gaveUp' | 'ready';

/**
 * Survives the free-tier cold start, then restores the session before any route renders
 * (Design.md 8.1 "App boot"): protected routes must not flash /login while a session exists.
 */
export const AppBootstrap = ({ children }: { children: ReactNode }) => {
  const [phase, setPhase] = useState<Phase>('splash');
  const [retryIn, setRetryIn] = useState<number | null>(null);
  const [slow, setSlow] = useState(false);
  const run = useRef(0);

  const start = useCallback(async () => {
    const runId = ++run.current;
    const alive = () => run.current === runId;
    const startedAt = Date.now();
    setSlow(false);
    const wakingTimer = setTimeout(() => alive() && setPhase((p) => (p === 'splash' ? 'waking' : p)), SHOW_WAKING_AFTER_MS);

    for (let attempt = 0; alive(); attempt++) {
      setRetryIn(null);
      if (await pingHealth()) break;
      if (!alive()) return;
      const delay = HEALTH_BACKOFF_MS[Math.min(attempt, HEALTH_BACKOFF_MS.length - 1)];
      if (Date.now() - startedAt + delay > GIVE_UP_AFTER_MS) {
        clearTimeout(wakingTimer);
        setPhase('gaveUp');
        return;
      }
      setPhase('waking');
      setSlow(Date.now() - startedAt > SLOW_AFTER_MS);
      for (let left = Math.ceil(delay / 1000); left > 0 && alive(); left--) {
        setRetryIn(left);
        await new Promise((resolve) => setTimeout(resolve, 1000));
      }
    }
    clearTimeout(wakingTimer);
    if (!alive()) return;

    const status = await restoreSession();
    if (!alive()) return;
    if (status) navigateTo(status.redirect, { replace: true, state: { message: status.message } });
    setPhase('ready');
  }, []);

  useEffect(() => {
    void start();
    return () => {
      run.current++;
    };
  }, [start]);

  if (phase === 'ready') return <>{children}</>;
  if (phase === 'splash') return <SplashScreen />;
  return (
    <WakingUpScreen
      retryIn={retryIn}
      gaveUp={phase === 'gaveUp'}
      slow={slow}
      onRetry={() => {
        setPhase('waking');
        void start();
      }}
    />
  );
};
