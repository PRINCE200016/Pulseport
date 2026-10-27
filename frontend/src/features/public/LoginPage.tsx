import { useMemo, useState } from 'react';
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import { Button } from 'antd';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { statusRouteFor, toApiError } from '../../api/errors';
import { homeFor, safeNext, useAuthStore, type AuthUser } from '../../store/authStore';
import { applyServerErrors, FormAlert, PasswordField, TextField } from '../../components/form/form';
import { AuthHeading, retryMinutes } from './shared';
import './public-screens.css';

type LoginValues = { identifier: string; password: string };

/** Log in (Design.md 8.1): routes by role, honours ?next= inside the user's own area. */
export const LoginPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  // Sent here by the branch check-in QR (/app/check-in/:token): a trial guest has no account (#6)
  const trialToken = /^\/app\/check-in\/([^/?#]+)/.exec(params.get('next') ?? '')?.[1] ?? null;
  const user = useAuthStore((s) => s.user);
  const mustChange = useAuthStore((s) => s.mustChangePassword);
  const [alert, setAlert] = useState<string | null>(null);

  const schema = useMemo(
    () =>
      z.object({
        identifier: z.string().trim().min(1, t('public.login.identifierRequired')),
        password: z.string().min(1, t('public.login.passwordRequired')),
      }),
    [t],
  );
  const { control, handleSubmit, setError, formState } = useForm<LoginValues>({
    resolver: zodResolver(schema),
    defaultValues: { identifier: '', password: '' },
  });

  if (user && !formState.isSubmitting) {
    return <Navigate to={mustChange ? '/change-password' : homeFor(user.role)} replace />;
  }

  const onSubmit = async (values: LoginValues) => {
    setAlert(null);
    try {
      const data = await http.post<Schemas['LoginResponse']>('/auth/login', {
        identifier: values.identifier.trim(),
        password: values.password,
      });
      const signedIn = data.user as AuthUser;
      useAuthStore.getState().setAuth(signedIn, data.accessToken ?? '', !!data.mustChangePassword);
      navigate(data.mustChangePassword ? '/change-password' : safeNext(params.get('next'), signedIn.role), { replace: true });
    } catch (error) {
      const apiError = toApiError(error);
      // Account and gym states were already routed to their status page by the API client
      if (statusRouteFor(apiError.code)) return;
      if (apiError.code === 'INVALID_CREDENTIALS') setAlert(t('public.login.invalidCredentials'));
      else if (apiError.code === 'PHONE_LOGIN_AMBIGUOUS') setAlert(t('public.login.phoneAmbiguous'));
      else if (apiError.code === 'RATE_LIMITED') setAlert(t('public.rateLimitedMinutes', { count: retryMinutes(apiError.retryAfter) }));
      else if (apiError.code === 'OFFLINE' || apiError.code === 'NETWORK_ERROR') setAlert(t('errors.network'));
      else if (apiError.fieldErrors.length) applyServerErrors(error, setError);
      else setAlert(apiError.message ?? t('errors.generic'));
    }
  };

  return (
    <div className="pp-auth">
      <p className="pp-brand-tagline">{t('app.tagline')}</p>
      <AuthHeading title={t('public.login.title')} />
      <form className="pp-form-stack" onSubmit={handleSubmit(onSubmit)} noValidate>
        <TextField
          control={control}
          name="identifier"
          label={t('public.login.identifier')}
          type="text"
          inputMode="email"
          autoComplete="username"
          spellCheck={false}
        />
        <PasswordField control={control} name="password" label={t('public.login.password')} autoComplete="current-password" />
        <FormAlert>{alert}</FormAlert>
        <Button type="primary" htmlType="submit" size="large" block loading={formState.isSubmitting}>
          {t('public.login.submit')}
        </Button>
        <Link to="/forgot-password" className="pp-auth__link">
          {t('public.login.forgot')}
        </Link>
        {trialToken && (
          <Link to={`/check-in/${trialToken}/trial`} className="pp-auth__link pp-auth__link--strong">
            {t('public.trial.link')}
          </Link>
        )}
      </form>
    </div>
  );
};
