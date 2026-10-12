import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import axios, { AxiosError } from 'axios';
import { restoreSession } from './bootstrap';
import { apiClient } from '../api/axios';
import { setNavigator } from './navigation';
import { useAuthStore } from '../store/authStore';

describe('restoreSession', () => {
  beforeEach(() => {
    setNavigator(vi.fn());
    useAuthStore.setState({ user: null, accessToken: null, status: 'unknown' });
    localStorage.setItem('pp-session', '1');
  });
  afterEach(() => vi.restoreAllMocks());

  it('restores the user from the refresh cookie', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: { data: { accessToken: 'fresh' } } });
    apiClient.defaults.adapter = vi.fn(async (config) => ({
      status: 200, statusText: '', headers: {}, config,
      data: { data: { id: 7, role: 'MEMBER', fullName: 'Priya Nair' } },
    }));

    expect(await restoreSession()).toBeNull();
    const state = useAuthStore.getState();
    expect(state.status).toBe('signedIn');
    expect(state.user?.fullName).toBe('Priya Nair');
    expect(state.accessToken).toBe('fresh');
  });

  it('skips the refresh call on a device that never signed in', async () => {
    localStorage.removeItem('pp-session');
    const refresh = vi.spyOn(axios, 'post');
    expect(await restoreSession()).toBeNull();
    expect(refresh).not.toHaveBeenCalled();
    expect(useAuthStore.getState().status).toBe('signedOut');
  });

  it('treats a missing or invalid refresh cookie as signed out', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(
      new AxiosError('no', '401', undefined, null, { status: 401, statusText: '', headers: {}, config: {} as never, data: { errorCode: 'TOKEN_INVALID' } }),
    );
    expect(await restoreSession()).toBeNull();
    expect(useAuthStore.getState().status).toBe('signedOut');
  });

  it('returns the status page when the branch was deactivated', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(
      new AxiosError('no', '403', undefined, null, {
        status: 403, statusText: '', headers: {}, config: {} as never,
        data: { errorCode: 'BRANCH_INACTIVE', message: 'This branch is inactive.' },
      }),
    );
    expect(await restoreSession()).toEqual({ redirect: '/inactive?reason=branch', message: 'This branch is inactive.' });
  });
});
