import { useState } from 'react';
import { Button } from 'antd';
import { CheckCircleFilled } from '@ant-design/icons';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { http } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { applyServerErrors, FormAlert, TextAreaField, TextField } from '../../../components/form/form';
import '../member.css';

const makeSchema = (t: TFunction) =>
  z.object({
    name: z.string().trim().min(2, t('welcome.enquiry.nameLength')).max(100, t('welcome.enquiry.nameLength')),
    phone: z.string().trim().min(10, t('form.invalidPhone')).max(16, t('form.invalidPhone')),
    email: z.string().trim().email(t('form.invalidEmail')).max(160).or(z.literal('')),
    interest: z.string().trim().max(200),
  });
type Values = z.infer<ReturnType<typeof makeSchema>>;

/**
 * "Want to join?" on the gym's public page (#18, D79): a visitor leaves name and phone, the gym gets
 * an enquiry (source Website) and calls back. Shown only while the branch accepts enquiries.
 */
export const JoinEnquiry = ({ branchQrToken }: { branchQrToken: string }) => {
  const { t } = useTranslation();
  const [sent, setSent] = useState<string | null>(null);
  const [alert, setAlert] = useState<string | null>(null);
  // Honeypot: people never see or fill it; bots that fill every field are dropped by the server
  const [website, setWebsite] = useState('');
  const { control, handleSubmit, setError, formState } = useForm<Values>({
    resolver: zodResolver(makeSchema(t)),
    defaultValues: { name: '', phone: '', email: '', interest: '' },
  });

  const onSubmit = async (v: Values) => {
    setAlert(null);
    try {
      await http.post(`/public/join/${encodeURIComponent(branchQrToken)}/enquiry`, {
        name: v.name.trim(),
        phone: v.phone.trim(),
        email: v.email.trim() || undefined,
        interest: v.interest.trim() || undefined,
        website,
      });
      setSent(t('welcome.enquiry.thanks'));
    } catch (error) {
      const apiError = toApiError(error);
      if (apiError.fieldErrors.length) applyServerErrors(error, setError);
      else setAlert(apiError.code === 'NETWORK_ERROR' || apiError.code === 'OFFLINE' ? t('errors.network') : (apiError.message ?? t('errors.generic')));
    }
  };

  return (
    <section className="pp-welcome__section pp-join-enquiry" aria-labelledby="pp-join-enquiry-title">
      <h2 id="pp-join-enquiry-title" className="pp-welcome__heading">
        {t('welcome.enquiry.title')}
      </h2>
      {sent ? (
        <p className="pp-join-enquiry__done" role="status">
          <CheckCircleFilled aria-hidden="true" /> {sent}
        </p>
      ) : (
        <form className="pp-form-stack" onSubmit={handleSubmit(onSubmit)} noValidate>
          <p className="pp-muted">{t('welcome.enquiry.intro')}</p>
          <TextField control={control} name="name" label={t('welcome.enquiry.name')} autoComplete="name" maxLength={100} />
          <TextField control={control} name="phone" label={t('welcome.enquiry.phone')} type="tel" inputMode="tel" autoComplete="tel" maxLength={16} />
          <TextField control={control} name="email" label={t('welcome.enquiry.email')} required={false} type="email" inputMode="email" autoComplete="email" />
          <TextAreaField control={control} name="interest" label={t('welcome.enquiry.interest')} required={false} maxLength={200} />
          <label className="pp-honeypot" aria-hidden="true">
            Website
            <input type="text" name="website" tabIndex={-1} autoComplete="off" value={website} onChange={(e) => setWebsite(e.target.value)} />
          </label>
          <FormAlert>{alert}</FormAlert>
          <Button type="primary" htmlType="submit" size="large" block loading={formState.isSubmitting}>
            {t('welcome.enquiry.submit')}
          </Button>
        </form>
      )}
    </section>
  );
};
