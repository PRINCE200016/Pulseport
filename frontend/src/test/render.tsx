import type { ReactElement } from 'react';
import { render } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import '../i18n/i18n';
import { useAuthStore, type AuthUser, type UserRole } from '../store/authStore';

export const signIn = (role: UserRole, extra: Partial<AuthUser> = {}) =>
  useAuthStore.getState().setAuth({ id: 1, role, fullName: 'Rahul Sharma', email: 'rahul@example.com', ...extra }, 'token');

/** Renders routes at a path with a fresh query client; queries never hit the network unless mocked. */
export const renderAt = (path: string, routes: ReactElement) => {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          {routes}
          <Route path="/login" element={<div>Login screen</div>} />
          <Route path="/change-password" element={<div>Change password screen</div>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
};
