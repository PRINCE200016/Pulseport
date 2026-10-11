import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from './axios';
import { setNavigator } from '../app/navigation';
import { useAuthStore } from '../store/authStore';

type Handler = (config: InternalAxiosRequestConfig) => { status: number; data?: unknown; headers?: Record<string, string> };

const useServer = (handler: Handler) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const { status, data = {}, headers = {} } = handler(config);
    const response = { status, data, headers, config, statusText: '' };
    if (status >= 400) throw new AxiosError('request failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const error = (status: number, errorCode: string, headers: Record<string, string> = {}) => ({
  status,
  data: { success: false, errorCode, message: `${errorCode} message` },
  headers,
});

describe('API client', () => {
  const navigate = vi.fn();

  beforeEach(() => {
    navigate.mockReset();
    setNavigator(navigate);
    useAuthStore.getState().setAuth({ id: 1, role: 'GYM_OWNER', fullName: 'Asha Rao' }, 'old');
  });
  afterEach(() => vi.restoreAllMocks());

  it('refreshes once for parallel requests with an expired token, then retries both', async () => {
    const refresh = vi.spyOn(axios, 'post').mockResolvedValue({ data: { data: { accessToken: 'new' } } });
    useServer((config) =>
      config.headers.Authorization === 'Bearer new' ? { status: 200, data: { data: config.url } } : error(401, 'TOKEN_EXPIRED'),
    );

    const [a, b] = await Promise.all([apiClient.get('/a'), apiClient.get('/b')]);

    expect(refresh).toHaveBeenCalledTimes(1);
    expect(refresh.mock.calls[0]![0]).toBe('/api/v1/auth/refresh');
    expect([a.data.data, b.data.data]).toEqual(['/a', '/b']);
    expect(useAuthStore.getState().accessToken).toBe('new');
  });

  it('signs out to /login with the current path when the refresh fails', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(new AxiosError('no', '401'));
    useServer(() => error(401, 'TOKEN_EXPIRED'));

    await expect(apiClient.get('/owner/members')).rejects.toBeInstanceOf(AxiosError);

    expect(useAuthStore.getState().status).toBe('signedOut');
    expect(navigate).toHaveBeenCalledWith(expect.stringMatching(/^\/login\?next=/), { replace: true });
  });

  it.each([
    ['GYM_ON_HOLD', '/unavailable?reason=on-hold'],
    ['GYM_BLOCKED', '/unavailable?reason=blocked'],
    ['BRANCH_INACTIVE', '/inactive?reason=branch'],
    ['ACCOUNT_PENDING', '/pending'],
    ['GYM_REJECTED', '/rejected'],
    ['PASSWORD_CHANGE_REQUIRED', '/change-password'],
  ])('routes %s to its status page with the API message', async (code, route) => {
    useServer(() => error(403, code));
    await expect(apiClient.get('/owner/dashboard')).rejects.toBeInstanceOf(AxiosError);
    expect(navigate).toHaveBeenCalledWith(route, { replace: true, state: { message: `${code} message` } });
  });

  it('leaves public form errors to the page instead of routing to a status page', async () => {
    useServer(() => error(403, 'BRANCH_INACTIVE'));
    await expect(apiClient.post('/public/join/abc', {})).rejects.toBeInstanceOf(AxiosError);
    expect(navigate).not.toHaveBeenCalled();
  });

  it('retries a rate-limited GET once when Retry-After is short', async () => {
    let calls = 0;
    const adapter = useServer(() => (++calls === 1 ? error(429, 'RATE_LIMITED', { 'retry-after': '0' }) : { status: 200 }));
    await apiClient.get('/owner/members');
    expect(adapter).toHaveBeenCalledTimes(2);
  });

  it('never retries a rate-limited write', async () => {
    const adapter = useServer(() => error(429, 'RATE_LIMITED', { 'retry-after': '0' }));
    await expect(apiClient.post('/owner/branches', {})).rejects.toBeInstanceOf(AxiosError);
    expect(adapter).toHaveBeenCalledTimes(1);
  });

  it('tracks the grace header and clears it when it is gone', async () => {
    useServer(() => ({ status: 200, headers: { 'x-gym-status': 'GRACE' } }));
    await apiClient.get('/owner/dashboard');
    expect(useAuthStore.getState().gymStatus).toBe('GRACE');

    useServer(() => ({ status: 200 }));
    await apiClient.get('/owner/dashboard');
    expect(useAuthStore.getState().gymStatus).toBeNull();
  });
});
