import { useEffect, useState } from 'react';
import { isRouteErrorResponse, useLocation, useRouteError } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { PulseTrace } from './brand/PulseTrace';
import './system.css';

/** A chunk of an older deploy that is gone: one reload fetches the new app. */
const CHUNK_ERROR = /Failed to fetch dynamically imported module|Importing a module script failed|error loading dynamically imported module|Loading chunk [\w-]+ failed/i;
const RELOAD_KEY = 'pp-chunk-reload-at';
const RELOAD_GAP_MS = 30_000;

/** The commit and the main bundle this page runs: an old bundle here means a stale cache. */
const buildInfo = () => {
  const bundle = document.querySelector<HTMLScriptElement>('script[type="module"][src*="/assets/index-"]')?.src.split('/').pop();
  return `Build: ${__BUILD_ID__}${bundle ? ` (${bundle})` : ''}`;
};

const describe = (error: unknown) => {
  if (isRouteErrorResponse(error)) return { message: `${error.status} ${error.statusText}`, stack: '' };
  if (error instanceof Error) return { message: `${error.name}: ${error.message}`, stack: error.stack ?? '' };
  return { message: String(error), stack: '' };
};

/** Home of the area the user was in, so "Go home" leaves the broken screen. */
const homeFor = (path: string) => ['/app', '/owner', '/branch', '/platform'].find((area) => path.startsWith(area)) ?? '/';

/** Reloads once after a failed chunk import; false when it already tried a moment ago. */
const reloadForNewDeploy = () => {
  try {
    const last = Number(sessionStorage.getItem(RELOAD_KEY) ?? 0);
    if (Date.now() - last < RELOAD_GAP_MS) return false;
    sessionStorage.setItem(RELOAD_KEY, String(Date.now()));
  } catch {
    return false;
  }
  window.location.reload();
  return true;
};

/**
 * Shown instead of React Router's developer error page when a screen crashes. Offers Reload and
 * Go home, and keeps the technical details (error, top of the stack, screen, browser/WebView
 * version) one tap away so a member can copy or screenshot them for support.
 */
export const RouteError = () => {
  const { t } = useTranslation();
  const error = useRouteError();
  const { message, stack } = describe(error);
  const [reloading] = useState(() => CHUNK_ERROR.test(message) && reloadForNewDeploy());
  const [copied, setCopied] = useState(false);
  // The router's location: correct in the app and in tests (window.location is not the route there)
  const location = useLocation();
  const path = location.pathname;
  const details = [
    message,
    stack.split('\n').slice(1, 9).join('\n'),
    `Screen: ${path}${location.search}`,
    buildInfo(),
    `Browser: ${navigator.userAgent}`,
    `Time: ${new Date().toISOString()}`,
  ]
    .filter(Boolean)
    .join('\n');

  useEffect(() => {
    console.error('Screen crashed', error);
  }, [error]);

  if (reloading) return null;

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(details);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  };

  return (
    <main className="pp-system-screen">
      <section className="pp-error-result" aria-labelledby="pp-crash-title">
        <PulseTrace flat width={120} />
        <h1 id="pp-crash-title" className="pp-system-screen__title">
          {t('errors.crash.title')}
        </h1>
        <p className="pp-system-screen__body">{t('errors.crash.body')}</p>
        <div className="pp-route-error__actions">
          <button type="button" className="pp-button-link pp-pressable" onClick={() => window.location.reload()}>
            {t('errors.crash.reload')}
          </button>
          <a href={homeFor(path)} className="pp-button-link pp-button-link--quiet pp-pressable">
            {t('errors.goHome')}
          </a>
        </div>
        <details className="pp-route-error__details">
          <summary>{t('errors.crash.details')}</summary>
          <pre>{details}</pre>
          <button type="button" className="pp-button-link pp-button-link--quiet pp-pressable" onClick={() => void copy()}>
            {copied ? t('errors.crash.copied') : t('errors.crash.copy')}
          </button>
        </details>
      </section>
    </main>
  );
};
