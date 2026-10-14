import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { http } from '../../api/http';
import { useAuthStore, type AuthUser } from '../../store/authStore';
import { Logo } from './PulseTrace';
import './brand.css';

/**
 * The member header's brand (Design.md 2.3, 8.8): the gym's logo and name when the gym has a logo,
 * the PulsePort mark with the gym name when it has none, and the full PulsePort lockup when the gym
 * is unknown or the image cannot load. The login response carries no branding, so the fields come
 * from GET /auth/me (cached for the session).
 */
export const GymBrandSlot = () => {
  const user = useAuthStore((s) => s.user);
  const me = useQuery({
    queryKey: ['auth', 'me'],
    queryFn: () => http.get<AuthUser>('/auth/me'),
    enabled: !!user,
    staleTime: 10 * 60_000,
  });
  const gymName = me.data?.gymName ?? user?.gymName ?? null;
  const logoUrl = me.data?.gymLogoUrl ?? user?.gymLogoUrl ?? null;
  const [failed, setFailed] = useState(false);
  useEffect(() => setFailed(false), [logoUrl]);

  if (!gymName) return <Logo />;
  return (
    <span className="pp-gym-brand">
      {logoUrl && !failed ? (
        <img className="pp-gym-brand__logo" src={logoUrl} alt="" onError={() => setFailed(true)} />
      ) : (
        <Logo wordmark={false} size={28} />
      )}
      <span className="pp-gym-brand__name">{gymName}</span>
    </span>
  );
};
