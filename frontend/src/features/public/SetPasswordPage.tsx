import { useMemo, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Button } from 'antd';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import { applyServerErrors, PasswordField } from '../../components/form/form';
import { StickyActionBar } from '../../components/ui/controls';
import { PulseTrace } from '../../components/brand/PulseTrace';
import { AuthHeading, newPasswordShape, passwordsMatch } from './shared';
import './public-screens.css';

type Values = { newPassword: string; confirm: string };

/** /set-password?token= for accounts created without a password (Design.md 8.1). */
export const SetPasswordPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const [invalid, setInvalid] = useState(!token);
  const schema = useMemo(() => z.object(newPasswordShape(t)).refine(...passwordsMatch(t)), [t]);
  const { control, handleSubmit, setError, formState } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { newPassword: '', confirm: '' },
  });

  if (invalid) {
    return (
      <div className="pp-auth pp-auth--center">
        <PulseTrace flat width={120} />
        <AuthHeading title={t('public.setPassword.invalidTitle')}>{t('public.setPassword.invalidBody')}</AuthHeading>
      </div>
    );
  }

  const onSubmit = async ({ newPassword }: Values) => {
    try {
      await http.post('/auth/set-password', { token, password: newPassword });
      toast.success(t('public.setPassword.success'));
      navigate('/login', { replace: true });
    } catch (error) {
      const apiError = toApiError(error);
      // An unknown, used or expired link comes back as a validation error on "token"
      if (apiError.fieldErrors.some((f) => f.field === 'token')) setInvalid(true);
      else applyServerErrors(error, setError, { fieldMap: { password: 'newPassword' } });
    }
  };

  return (
    <div className="pp-auth">
      <AuthHeading title={t('public.setPassword.title')}>{t('public.setPassword.intro')}</AuthHeading>
      <form className="pp-form-stack pp-auth__form" onSubmit={handleSubmit(onSubmit)} noValidate>
        <PasswordField control={control} name="newPassword" label={t('public.changePassword.new')} hint={t('public.changePassword.hint')} />
        <PasswordField control={control} name="confirm" label={t('public.changePassword.confirm')} />
        <StickyActionBar>
          <Button type="primary" htmlType="submit" size="large" loading={formState.isSubmitting}>
            {t('public.setPassword.submit')}
          </Button>
        </StickyActionBar>
      </form>
    </div>
  );
};
