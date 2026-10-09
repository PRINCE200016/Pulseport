import { create } from 'zustand';

export type UserRole = 'PLATFORM_ADMIN' | 'GYM_OWNER' | 'BRANCH_ADMIN' | 'MEMBER';

export interface AuthUser {
  id: number;
  role: UserRole;
  gymId?: number | null;
  branchId?: number | null;
  email: string;
  fullName: string;
  userCode?: string;
  mustChangePassword?: boolean;
}

interface AuthState {
  user: AuthUser | null;
  accessToken: string | null;
  isAuthenticated: boolean;
  gymStatus: string | null;
  isInitialized: boolean;
  setAuth: (user: AuthUser, token: string) => void;
  setAccessToken: (token: string) => void;
  setGymStatus: (status: string | null) => void;
  setInitialized: (initialized: boolean) => void;
  logout: () => void;
}

export const useAuthStore = create<AuthState>((set) => ({
  user: null,
  accessToken: null,
  isAuthenticated: false,
  gymStatus: null,
  isInitialized: false,

  setAuth: (user, token) =>
    set({
      user,
      accessToken: token,
      isAuthenticated: true,
      isInitialized: true,
    }),

  setAccessToken: (token) =>
    set({
      accessToken: token,
      isAuthenticated: true,
    }),

  setGymStatus: (gymStatus) =>
    set({
      gymStatus,
    }),

  setInitialized: (isInitialized) =>
    set({
      isInitialized,
    }),

  logout: () =>
    set({
      user: null,
      accessToken: null,
      isAuthenticated: false,
      gymStatus: null,
      isInitialized: true,
    }),
}));
