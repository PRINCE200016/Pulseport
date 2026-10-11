import { useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useMutation } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { http, type Schemas } from '../../../api/http';
import { toast } from '../../../app/navigation';
import { useAuthStore } from '../../../store/authStore';
import { PageHeader } from '../../../components/ui/Page';
import { StickyActionBar } from '../../../components/ui/controls';
import { applyServerErrors, PasswordField } from '../../../components/form/form';
import { SaveButton } from '../components/SaveButton';
import '../member.css';

const schema = (t: TFunction) =>
  z
    .object({
      currentPassword: z.string().min(1, t('form.required')),
      newPassword: z.string().min(8, t('form.passwordLength')).max(72, t('form.passwordLength')),
      confirm: z.string(),
    })
    .refine((v) => v.newPassword === v.confirm, { path: ['confirm'], message: t('form.passwordsDiffer') });
type Values = z.infer<ReturnType<typeof schema>>;

/** Voluntary password change inside the member shell (Design.md 8.1 Change password). */
export const PasswordPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const resolver = useMemo(() => zodResolver(schema(t)), [t]);
  const form = useForm<Values>({ resolver, defaultValues: { currentPassword: '', newPassword: '', confirm: '' } });
  const change = useMutation({
    mutationFn: (v: Values) =>
      http.post<Schemas['ChangePasswordResponse']>('/auth/change-password', { currentPassword: v.currentPassword, newPassword: v.newPassword }),
    onSuccess: (data) => {
      // every refresh token was revoked; this session continues on the new pair
      if (data?.accessToken) useAuthStore.getState().setAccessToken(data.accessToken);
      toast.success(t('member.password.changed'));
      navigate('/app/me', { replace: true });
    },
    onError: (error) => {
      const apiError = applyServerErrors(error, form.setError, { toastOther: false });
      if (apiError.code === 'INVALID_CREDENTIALS') {
        form.setError('currentPassword', { type: 'server', message: t('member.password.wrongCurrent') }, { shouldFocus: true });
      } else if (!apiError.fieldErrors.length) {
        toast.error(apiError.message ?? t('errors.generic'));
      }
    },
  });

  return (
    <div className="pp-member-page">
      <PageHeader title={t('account.changePassword')} back="/app/me" />
      <form className="pp-form-stack" noValidate onSubmit={form.handleSubmit((v) => change.mutate(v))}>
        <PasswordField control={form.control} name="currentPassword" label={t('member.password.current')} autoComplete="current-password" />
        <PasswordField control={form.control} name="newPassword" label={t('member.password.new')} hint={t('form.passwordLength')} />
        <PasswordField control={form.control} name="confirm" label={t('member.password.confirm')} />
        <StickyActionBar>
          <SaveButton htmlType="submit" label={t('account.changePassword')} loading={change.isPending} saved={false} />
        </StickyActionBar>
      </form>
    </div>
  );
};

export default PasswordPage;
