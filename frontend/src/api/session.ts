import { apiClient } from './axios';
import { useAuthStore } from '../store/authStore';
import { queryClient } from '../app/queryClient';
import { navigateTo } from '../app/navigation';

/** Revokes the refresh token, clears everything held in memory and goes to /login (Design.md 8.6). */
export const logout = async () => {
  try {
    await apiClient.post('/auth/logout');
  } catch {
    // Signing out locally must work even when the server is unreachable
  }
  useAuthStore.getState().logout();
  queryClient.clear();
  navigateTo('/login', { replace: true });
};
