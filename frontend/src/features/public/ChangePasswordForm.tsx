import { useMemo } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { Button } from 'antd';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { statusRouteFor, toApiError } from '../../api/errors';
import { logout } from '../../api/session';
import { toast } from '../../app/navigation';
import { homeFor, useAuthStore } from '../../store/authStore';
import { applyServerErrors, PasswordField } from '../../components/form/form';
import { StickyActionBar } from '../../components/ui/controls';
import { AuthHeading, newPasswordShape, passwordsMatch } from './shared';
import './public-screens.css';

type Values = { currentPassword: string; newPassword: string; confirm: string };

/**
 * Current + new password (Design.md 8.1). `forced` is the PublicLayout variant shown while the
 * temporary password is still set; the voluntary one lives inside each role shell.
 */
export const ChangePasswordForm = ({ forced = false }: { forced?: boolean }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const schema = useMemo(
    () =>
      z
        .object({ currentPassword: z.string().min(1, t('public.changePassword.currentRequired')), ...newPasswordShape(t) })
        .refine(...passwordsMatch(t)),
    [t],
  );
  const { control, handleSubmit, setError, formState } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { currentPassword: '', newPassword: '', confirm: '' },
  });

  const onSubmit = async ({ currentPassword, newPassword }: Values) => {
    try {
      const data = await http.post<Schemas['ChangePasswordResponse']>('/auth/change-password', { currentPassword, newPassword });
      const store = useAuthStore.getState();
      if (data.accessToken) store.setAccessToken(data.accessToken);
      store.setMustChangePassword(false);
      toast.success(t('public.changePassword.success'));
      navigate(store.user ? homeFor(store.user.role) : '/login', { replace: true });
    } catch (error) {
      const apiError = toApiError(error);
      if (statusRouteFor(apiError.code)) return;
      if (apiError.code === 'INVALID_CREDENTIALS') {
        setError('currentPassword', { type: 'server', message: t('public.changePassword.currentIncorrect') }, { shouldFocus: true });
      } else {
        applyServerErrors(error, setError);
      }
    }
  };

  return (
    <form className="pp-form-stack pp-auth__form" onSubmit={handleSubmit(onSubmit)} noValidate>
      <PasswordField control={control} name="currentPassword" label={t('public.changePassword.current')} autoComplete="current-password" />
      <PasswordField control={control} name="newPassword" label={t('public.changePassword.new')} hint={t('public.changePassword.hint')} />
      <PasswordField control={control} name="confirm" label={t('public.changePassword.confirm')} />
      <StickyActionBar>
        <Button type="primary" htmlType="submit" size="large" loading={formState.isSubmitting}>
          {t('public.changePassword.submit')}
        </Button>
      </StickyActionBar>
      {forced && (
        <Button type="link" className="pp-auth__text-button" onClick={() => void logout()}>
          {t('account.logout')}
        </Button>
      )}
    </form>
  );
};

/** /change-password: forced variant; only reachable with a session. */
export const ForcedChangePasswordPage = () => {
  const { t } = useTranslation();
  const user = useAuthStore((s) => s.user);
  if (!user) return <Navigate to="/login" replace />;
  return (
    <div className="pp-auth">
      <AuthHeading title={t('public.changePassword.forcedTitle')}>{t('public.changePassword.forcedBody')}</AuthHeading>
      <ChangePasswordForm forced />
    </div>
  );
};
