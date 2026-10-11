import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { useAuthStore } from '../store/authStore';
import { navigateTo, toast } from '../app/navigation';
import { statusRouteFor, toApiError, type ApiEnvelope } from './errors';
import i18n from '../i18n/i18n';

// Always relative: Vercel rewrites /api to Render, Vite proxies it in development (CLAUDE.md)
export const API_BASE_URL = '/api/v1';

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  headers: { 'Content-Type': 'application/json' },
});

type RetryConfig = InternalAxiosRequestConfig & { _refreshed?: boolean; _rateRetried?: boolean };

let refreshing: Promise<string> | null = null;

/**
 * The refresh token rotates on every use and a reused one signs the user out everywhere (theft
 * detection), so refreshes are single-flight within a tab and serialised across tabs (Design.md 9).
 */
const withCrossTabLock = <T>(fn: () => Promise<T>): Promise<T> =>
  typeof navigator !== 'undefined' && navigator.locks?.request
    ? (navigator.locks.request('pp-refresh', fn) as Promise<T>)
    : fn();

export const refreshAccessToken = (): Promise<string> => {
  refreshing ??= withCrossTabLock(async () => {
    const response = await axios.post<ApiEnvelope<{ accessToken: string }>>(
      `${API_BASE_URL}/auth/refresh`,
      {},
      { withCredentials: true },
    );
    const token = response.data?.data?.accessToken;
    if (!token) throw new Error('Refresh response has no access token');
    useAuthStore.getState().setAccessToken(token);
    return token;
  }).finally(() => {
    refreshing = null;
  });
  return refreshing;
};

const isAuthEndpoint = (url?: string) => !!url && /\/auth\/(login|refresh|logout)$/.test(url);

const currentPath = () => `${window.location.pathname}${window.location.search}`;

const signOutToLogin = (reason?: string) => {
  useAuthStore.getState().logout();
  if (reason) toast.info(reason);
  navigateTo(`/login?next=${encodeURIComponent(currentPath())}`, { replace: true });
};

const wait = (seconds: number) => new Promise((resolve) => setTimeout(resolve, seconds * 1000));

apiClient.interceptors.request.use((config) => {
  const token = useAuthStore.getState().accessToken;
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

apiClient.interceptors.response.use(
  (response) => {
    const gymStatus = response.headers['x-gym-status'];
    // The header is sent only while the gym is in grace; its absence means the banner goes away
    if (response.config.url && !isAuthEndpoint(response.config.url)) {
      useAuthStore.getState().setGymStatus(gymStatus ?? null);
    }
    return response;
  },
  async (error: AxiosError) => {
    const config = error.config as RetryConfig | undefined;
    const apiError = toApiError(error);

    // Account and gym states leave the signed-in area for their status page
    // Public forms (join, gym registration) show these codes in place, e.g. "This branch isn't
    // taking registrations", so only signed-in requests leave for a status page
    const isPublic = !!config?.url?.startsWith('/public/');
    const statusRoute = isPublic ? null : statusRouteFor(apiError.code);
    if (statusRoute) {
      if (apiError.code === 'PASSWORD_CHANGE_REQUIRED') useAuthStore.getState().setMustChangePassword(true);
      navigateTo(statusRoute, { replace: true, state: { message: apiError.message } });
      return Promise.reject(error);
    }

    if (!config || isAuthEndpoint(config.url)) return Promise.reject(error);

    // Expired access token: refresh once (queued with any parallel request), then retry
    if (apiError.code === 'TOKEN_EXPIRED' && !config._refreshed) {
      config._refreshed = true;
      try {
        const token = await refreshAccessToken();
        config.headers.Authorization = `Bearer ${token}`;
        return apiClient(config);
      } catch (refreshError) {
        const refreshApiError = toApiError(refreshError);
        const route = statusRouteFor(refreshApiError.code);
        if (route) navigateTo(route, { replace: true, state: { message: refreshApiError.message } });
        else signOutToLogin(i18n.t('session.ended'));
        return Promise.reject(error);
      }
    }

    // Malformed or revoked token, or the account changed since sign-in: no retry of this call;
    // one silent refresh decides whether the session survives.
    if (apiError.code === 'TOKEN_INVALID') {
      useAuthStore.getState().setAccessToken('');
      try {
        await refreshAccessToken();
        if (apiError.message) toast.info(apiError.message);
      } catch {
        signOutToLogin(apiError.message ?? i18n.t('session.ended'));
      }
      return Promise.reject(error);
    }

    // Short rate-limit waits: retry a GET once; never auto-retry writes (Design.md 9)
    if (
      apiError.code === 'RATE_LIMITED' &&
      config.method === 'get' &&
      !config._rateRetried &&
      apiError.retryAfter !== undefined &&
      apiError.retryAfter <= 5
    ) {
      config._rateRetried = true;
      await wait(apiError.retryAfter);
      return apiClient(config);
    }

    return Promise.reject(error);
  },
);
