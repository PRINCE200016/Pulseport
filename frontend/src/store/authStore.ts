import { create } from 'zustand';

export type UserRole = 'PLATFORM_ADMIN' | 'GYM_OWNER' | 'BRANCH_ADMIN' | 'MEMBER';

/** UserSummaryDto from POST /auth/login and GET /auth/me. */
export interface AuthUser {
  id: number;
  role: UserRole;
  fullName: string;
  email?: string | null;
  phone?: string | null;
  userCode?: string | null;
  gymId?: number | null;
  branchId?: number | null;
  status?: string;
  uiLanguage?: string | null;
  /** Gym branding for the member header (M6.3); only GET /auth/me fills them, login leaves them null. */
  gymName?: string | null;
  gymLogoUrl?: string | null;
  /** Phase 7 features of the gym plan (D48); only GET /auth/me fills it. */
  planFeatures?: string[] | null;
}

/** unknown: boot has not finished restoring the session yet. */
export type SessionStatus = 'unknown' | 'signedIn' | 'signedOut';

interface AuthState {
  user: AuthUser | null;
  /** Kept in memory only, never in storage (CLAUDE.md, spec 11.5). */
  accessToken: string | null;
  status: SessionStatus;
  mustChangePassword: boolean;
  /** Last X-Gym-Status header: 'GRACE' shows the banner in the Owner and Branch shells. */
  gymStatus: string | null;
  setAuth: (user: AuthUser, token: string, mustChangePassword?: boolean) => void;
  setAccessToken: (token: string) => void;
  setUser: (user: AuthUser) => void;
  setMustChangePassword: (value: boolean) => void;
  setGymStatus: (status: string | null) => void;
  logout: () => void;
}

// A non-secret hint that this device signed in before: boot asks for a refresh only then, so signed-out
// visitors do not get a "Refresh token is missing" 401 on every page load. The token itself never
// leaves memory and the HttpOnly cookie.
const SESSION_HINT = 'pp-session';
const setSessionHint = (on: boolean) => {
  try {
    if (on) localStorage.setItem(SESSION_HINT, '1');
    else localStorage.removeItem(SESSION_HINT);
  } catch {
    // storage blocked: boot then always tries the refresh, which is still correct
  }
};
export const hasSessionHint = () => {
  try {
    return localStorage.getItem(SESSION_HINT) === '1';
  } catch {
    return true;
  }
};

export const useAuthStore = create<AuthState>((set) => ({
  user: null,
  accessToken: null,
  status: 'unknown',
  mustChangePassword: false,
  gymStatus: null,

  setAuth: (user, accessToken, mustChangePassword = false) => {
    setSessionHint(true);
    set({ user, accessToken, mustChangePassword, status: 'signedIn' });
  },
  setAccessToken: (accessToken) => set({ accessToken }),
  setUser: (user) => set({ user }),
  setMustChangePassword: (mustChangePassword) => set({ mustChangePassword }),
  setGymStatus: (gymStatus) => set({ gymStatus }),
  logout: () => {
    setSessionHint(false);
    set({ user: null, accessToken: null, mustChangePassword: false, gymStatus: null, status: 'signedOut' });
  },
}));

/** Home route per role (Design.md 8.0). */
export const homeFor = (role: UserRole): string =>
  ({ PLATFORM_ADMIN: '/platform', GYM_OWNER: '/owner', BRANCH_ADMIN: '/branch', MEMBER: '/app' })[role];

/** A ?next= link is honoured only when it points inside the user's own area (Design.md 8.0). */
export const safeNext = (next: string | null, role: UserRole): string => {
  const home = homeFor(role);
  if (!next || !next.startsWith('/') || next.startsWith('//')) return home;
  return next === home || next.startsWith(`${home}/`) || next.startsWith(`${home}?`) ? next : home;
};
