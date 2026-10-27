import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { Button } from 'antd';
import { CheckCircleFilled } from '@ant-design/icons';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { applyServerErrors, FormAlert, TextField } from '../../components/form/form';
import { formatDateTime, formatDay } from '../../utils/format';
import { AuthHeading } from './shared';
import './public-screens.css';

/** POST /public/check-in/{token}/trial (#6, D76). */
export interface TrialCheckIn {
  alreadyCheckedIn?: boolean;
  gymName?: string;
  branchName?: string;
  guestName?: string;
  checkInAt?: string;
  trialEnd?: string;
}

const schema = z.object({ trialCode: z.string().trim().min(1), phone: z.string().trim().min(10).max(16) });
type Values = z.infer<typeof schema>;

/**
 * /check-in/:token/trial (#6, D76): a trial guest has no account, so they check in from the branch
 * QR with the trial code staff gave them and their phone. No login.
 */
export const TrialCheckInPage = () => {
  const { t } = useTranslation();
  const { token = '' } = useParams();
  const [done, setDone] = useState<TrialCheckIn | null>(null);
  const [alert, setAlert] = useState<string | null>(null);
  const { control, handleSubmit, setError, formState } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { trialCode: '', phone: '' },
  });

  const onSubmit = async (values: Values) => {
    setAlert(null);
    try {
      setDone(await http.post<TrialCheckIn>(`/public/check-in/${encodeURIComponent(token)}/trial`, values));
    } catch (error) {
      const apiError = toApiError(error);
      if (apiError.fieldErrors.length) applyServerErrors(error, setError);
      else setAlert(apiError.code === 'NETWORK_ERROR' || apiError.code === 'OFFLINE' ? t('errors.network') : (apiError.message ?? t('errors.generic')));
    }
  };

  return (
    <div className="pp-auth">
      <AuthHeading title={t('public.trial.title')} />
      {done ? (
        <div className="pp-trial-done" role="status">
          <CheckCircleFilled className="pp-trial-done__icon" aria-hidden="true" />
          <p className="pp-trial-done__title">
            {done.alreadyCheckedIn ? t('public.trial.already', { name: done.guestName }) : t('public.trial.welcome', { name: done.guestName })}
          </p>
          <p>{t('public.trial.where', { gym: done.gymName, branch: done.branchName, time: formatDateTime(done.checkInAt) })}</p>
          {done.trialEnd && <p className="pp-muted">{t('public.trial.until', { date: formatDay(done.trialEnd) })}</p>}
        </div>
      ) : (
        <form className="pp-form-stack" onSubmit={handleSubmit(onSubmit)} noValidate>
          <p className="pp-muted">{t('public.trial.intro')}</p>
          <TextField control={control} name="trialCode" label={t('public.trial.code')} autoComplete="off" spellCheck={false} />
          <TextField control={control} name="phone" label={t('public.trial.phone')} type="tel" inputMode="tel" autoComplete="tel" />
          <FormAlert>{alert}</FormAlert>
          <Button type="primary" htmlType="submit" size="large" block loading={formState.isSubmitting}>
            {t('public.trial.submit')}
          </Button>
          <Link to={`/login?next=${encodeURIComponent(`/app/check-in/${token}`)}`} className="pp-auth__link">
            {t('public.trial.member')}
          </Link>
        </form>
      )}
    </div>
  );
};
