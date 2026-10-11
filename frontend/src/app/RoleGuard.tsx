import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuthStore, homeFor, type UserRole } from '../store/authStore';
import { ErrorResult } from '../components/ErrorResult';

/**
 * Route guard per shell (Design.md 7.1). Hiding is a convenience only: the backend enforces every
 * role rule and answers out-of-scope requests with 404.
 */
export const RoleGuard = ({ roles, children }: { roles: UserRole[]; children?: React.ReactNode }) => {
  const { pathname, search } = useLocation();
  const user = useAuthStore((s) => s.user);
  const mustChangePassword = useAuthStore((s) => s.mustChangePassword);

  if (!user) return <Navigate to={`/login?next=${encodeURIComponent(pathname + search)}`} replace />;
  if (mustChangePassword) return <Navigate to="/change-password" replace />;
  if (!roles.includes(user.role)) {
    return (
      <main id="main" className="pp-public__main">
        <ErrorResult code={403} home={homeFor(user.role)} />
      </main>
    );
  }
  return children ? <>{children}</> : <Outlet />;
};
