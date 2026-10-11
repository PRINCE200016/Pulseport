import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Button } from 'antd';
import { Controller, useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import { applyServerErrors, FormAlert, PasswordField, TextField } from '../../components/form/form';
import { StickyActionBar } from '../../components/ui/controls';
import { FadeIn } from '../../components/motion/motion';
import { OtpInput } from './OtpInput';
import { AuthHeading, newPasswordShape, passwordsMatch, retryMinutes } from './shared';
import './public-screens.css';

const RESEND_AFTER_S = 60;

/** "rahul.sharma@gmail.com" → "r***@gmail.com" */
export const maskEmail = (email: string) => {
  const [name, domain] = email.split('@');
  return domain ? `${name!.slice(0, 1)}***@${domain}` : email;
};

/** Step 1 email, step 2 code + new password (Design.md 8.1). */
export const ForgotPasswordPage = () => {
  const { t } = useTranslation();
  const [email, setEmail] = useState<string | null>(null);
  return (
    <div className="pp-auth">
      <AuthHeading title={t('public.forgot.title')}>
        {email ? t('public.forgot.sentTo', { email: maskEmail(email) }) : t('public.forgot.intro')}
      </AuthHeading>
      {email ? (
        <FadeIn>
          <ResetStep email={email} onChangeEmail={() => setEmail(null)} />
        </FadeIn>
      ) : (
        <EmailStep onSent={setEmail} />
      )}
    </div>
  );
};

/** Sends a code. Throws nothing; returns the alert text when the request was refused. */
const useSendCode = () => {
  const { t } = useTranslation();
  return async (email: string): Promise<{ ok: boolean; alert?: string; error?: unknown }> => {
    try {
      await http.post('/auth/forgot-password', { email });
      return { ok: true };
    } catch (error) {
      const apiError = toApiError(error);
      if (apiError.code === 'RATE_LIMITED') return { ok: false, alert: t('public.forgot.tooManyCodes', { count: retryMinutes(apiError.retryAfter) }) };
      if (apiError.code === 'VALIDATION_ERROR') return { ok: false, error };
      if (apiError.code === 'OFFLINE' || apiError.code === 'NETWORK_ERROR') return { ok: false, alert: t('errors.network') };
      return { ok: false, alert: apiError.message ?? t('errors.generic') };
    }
  };
};

const EmailStep = ({ onSent }: { onSent: (email: string) => void }) => {
  const { t } = useTranslation();
  const send = useSendCode();
  const [alert, setAlert] = useState<string | null>(null);
  const schema = useMemo(() => z.object({ email: z.string().trim().min(1, t('form.required')).email(t('form.invalidEmail')) }), [t]);
  const { control, handleSubmit, setError, formState } = useForm<{ email: string }>({
    resolver: zodResolver(schema),
    defaultValues: { email: '' },
  });

  const onSubmit = async ({ email }: { email: string }) => {
    setAlert(null);
    const trimmed = email.trim();
    const result = await send(trimmed);
    if (result.ok) onSent(trimmed);
    else if (result.error) applyServerErrors(result.error, setError);
    else setAlert(result.alert ?? null);
  };

  return (
    <form className="pp-form-stack" onSubmit={handleSubmit(onSubmit)} noValidate>
      <TextField control={control} name="email" label={t('public.forgot.email')} type="email" inputMode="email" autoComplete="email" spellCheck={false} />
      <FormAlert>{alert}</FormAlert>
      <Button type="primary" htmlType="submit" size="large" block loading={formState.isSubmitting}>
        {t('public.forgot.sendCode')}
      </Button>
      <Link to="/login" className="pp-auth__link">
        {t('public.forgot.backToLogin')}
      </Link>
    </form>
  );
};

type ResetValues = { otp: string; newPassword: string; confirm: string };

const ResetStep = ({ email, onChangeEmail }: { email: string; onChangeEmail: () => void }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const send = useSendCode();
  const [alert, setAlert] = useState<string | null>(null);
  const [wait, setWait] = useState(RESEND_AFTER_S);
  const [resending, setResending] = useState(false);

  useEffect(() => {
    if (wait <= 0) return;
    const timer = setTimeout(() => setWait((w) => w - 1), 1000);
    return () => clearTimeout(timer);
  }, [wait]);

  const schema = useMemo(
    () => z.object({ otp: z.string().regex(/^\d{6}$/, t('public.forgot.codeRequired')), ...newPasswordShape(t) }).refine(...passwordsMatch(t)),
    [t],
  );
  const { control, handleSubmit, setError, formState } = useForm<ResetValues>({
    resolver: zodResolver(schema),
    defaultValues: { otp: '', newPassword: '', confirm: '' },
  });

  const onSubmit = async ({ otp, newPassword }: ResetValues) => {
    setAlert(null);
    try {
      await http.post('/auth/reset-password', { email, otp, newPassword });
      toast.success(t('public.forgot.success'));
      navigate('/login', { replace: true });
    } catch (error) {
      const apiError = toApiError(error);
      if (apiError.code === 'INVALID_CREDENTIALS') setAlert(t('public.forgot.wrongCode'));
      else if (apiError.code === 'RATE_LIMITED') setAlert(t('public.rateLimitedMinutes', { count: retryMinutes(apiError.retryAfter) }));
      else if (apiError.code === 'OFFLINE' || apiError.code === 'NETWORK_ERROR') setAlert(t('errors.network'));
      else applyServerErrors(error, setError);
    }
  };

  const resend = async () => {
    setResending(true);
    setAlert(null);
    const result = await send(email);
    setResending(false);
    if (result.ok) {
      setWait(RESEND_AFTER_S);
      toast.info(t('public.forgot.resent'));
    } else setAlert(result.alert ?? t('errors.generic'));
  };

  return (
    <form className="pp-form-stack pp-auth__form" onSubmit={handleSubmit(onSubmit)} noValidate>
      <Controller
        control={control}
        name="otp"
        render={({ field, fieldState }) => (
          <OtpInput value={field.value} onChange={field.onChange} inputRef={field.ref} label={t('public.forgot.code')} error={fieldState.error?.message} />
        )}
      />
      <div className="pp-auth__row">
        <Button type="link" className="pp-auth__text-button" disabled={wait > 0} loading={resending} onClick={() => void resend()}>
          {wait > 0 ? t('public.forgot.resendIn', { count: wait }) : t('public.forgot.resend')}
        </Button>
        <Button type="link" className="pp-auth__text-button" onClick={onChangeEmail}>
          {t('public.forgot.changeEmail')}
        </Button>
      </div>
      <PasswordField control={control} name="newPassword" label={t('public.forgot.newPassword')} hint={t('public.changePassword.hint')} />
      <PasswordField control={control} name="confirm" label={t('public.forgot.confirm')} />
      <FormAlert>{alert}</FormAlert>
      <StickyActionBar>
        <Button type="primary" htmlType="submit" size="large" loading={formState.isSubmitting}>
          {t('public.forgot.submit')}
        </Button>
      </StickyActionBar>
    </form>
  );
};
