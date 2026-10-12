import axios from 'axios';
import { API_BASE_URL, apiClient, refreshAccessToken } from '../api/axios';
import { statusRouteFor, toApiError, type ApiEnvelope } from '../api/errors';
import { hasSessionHint, useAuthStore, type AuthUser } from '../store/authStore';

/** Backoff between /health attempts while a free-tier server wakes up (Design.md 9). */
export const HEALTH_BACKOFF_MS = [1000, 2000, 4000, 8000];

export const pingHealth = async (): Promise<boolean> => {
  try {
    // Plain axios: the health ping never carries a token and never touches the database
    await axios.get(`${API_BASE_URL}/health`, { timeout: 10000 });
    return true;
  } catch {
    return false;
  }
};

/**
 * Restores a session from the HttpOnly refresh cookie. Returns the status route to show when the
 * account or gym cannot continue (pending, inactive, unavailable…), otherwise null.
 */
export const restoreSession = async (): Promise<{ redirect: string; message?: string } | null> => {
  const store = useAuthStore.getState();
  if (!hasSessionHint()) {
    store.logout();
    return null;
  }
  try {
    await refreshAccessToken();
  } catch (error) {
    const apiError = toApiError(error);
    store.logout();
    const route = statusRouteFor(apiError.code);
    return route ? { redirect: route, message: apiError.message } : null;
  }
  try {
    const response = await apiClient.get<ApiEnvelope<AuthUser>>('/auth/me');
    const token = useAuthStore.getState().accessToken ?? '';
    store.setAuth(response.data.data, token);
    return null;
  } catch (error) {
    const apiError = toApiError(error);
    const route = statusRouteFor(apiError.code);
    // Forced password change keeps the session: only change-password, /auth/me and logout work
    if (apiError.code !== 'PASSWORD_CHANGE_REQUIRED') store.logout();
    return route ? { redirect: route, message: apiError.message } : null;
  }
};
