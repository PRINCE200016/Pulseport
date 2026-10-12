import { useEffect } from 'react';
import { Button, Skeleton, Typography } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import type { TFunction } from 'i18next';
import { useTranslation } from 'react-i18next';
import { apiClient } from '../../api/axios';
import { http } from '../../api/http';
import { toast } from '../../app/navigation';
import { PageHeader, PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { DownloadButton, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, FormAlert, NumberField } from '../../components/form/form';
import { toApiError } from '../../api/errors';
import { useAuthStore } from '../../store/authStore';
import type { Schemas } from '../../api/http';
import { invalidatePlatform, keys, api, type Settings } from './api';
import { useUnsavedGuard } from './shared';
import './platform.css';

const schema = (t: TFunction) => {
  const int = (min: number, max: number) =>
    z
      .number({ required_error: t('form.required'), invalid_type_error: t('form.required') })
      .int(t('platform.common.range', { min, max }))
      .min(min, t('platform.common.range', { min, max }))
      .max(max, t('platform.common.range', { min, max }));
  return z.object({ gracePeriodDays: int(0, 30), deletionRetentionDays: int(30, 365), chatRetentionDays: int(1, 30) });
};
type Values = z.infer<ReturnType<typeof schema>>;

/** The registration QR as an image; fetched with the access token, so it goes through apiClient. */
const QrPreview = ({ alt }: { alt: string }) => {
  const qr = useQuery({
    queryKey: [...keys.settings, 'qr'],
    queryFn: async () => URL.createObjectURL((await apiClient.get<Blob>('/platform/settings/registration-qr', { params: { format: 'png' }, responseType: 'blob' })).data),
    staleTime: Infinity,
  });
  useEffect(() => () => void (qr.data && URL.revokeObjectURL(qr.data)), [qr.data]);
  if (qr.isLoading) return <Skeleton.Image active className="pp-qr" />;
  if (!qr.data) return null;
  return <img src={qr.data} alt={alt} className="pp-qr" width={200} height={200} />;
};

/** Sends a test email to the signed-in admin to diagnose delivery (Design.md 8.2 Settings). */
export const TestEmailSection = () => {
  const { t } = useTranslation();
  const email = useAuthStore((s) => s.user?.email);
  const send = useMutation({ mutationFn: () => http.post<Schemas['TestEmailResultDto']>('/platform/settings/test-email') });
  const result = send.data;
  const failure = send.error ? toApiError(send.error) : null;
  return (
    <section className="pp-form-group pp-form-narrow" aria-labelledby="pp-test-email-title">
      <h2 className="pp-form-group__title" id="pp-test-email-title">
        {t('platform.settings.testEmail.title')}
      </h2>
      <p className="pp-muted pp-flush">{t('platform.settings.testEmail.intro')}</p>
      <Button size="large" block loading={send.isPending} onClick={() => send.mutate()} className="pp-test-email__button">
        {t('platform.settings.testEmail.send', { email: email ?? '' })}
      </Button>
      <div aria-live="polite">
        {result?.delivered && (
          <p className="pp-test-email--ok" role="status">
            {t('platform.settings.testEmail.delivered', { to: result.to, provider: result.provider })}
          </p>
        )}
        {result && !result.delivered && (
          <FormAlert>
            <strong>{t('platform.settings.testEmail.failed', { provider: result.provider })}</strong>
            <p className="pp-break pp-flush">{result.reason}</p>
            <p className="pp-flush">{t('platform.settings.testEmail.check')}</p>
          </FormAlert>
        )}
        {failure && (
          <FormAlert>{failure.code === 'RATE_LIMITED' ? t('platform.settings.testEmail.tooMany') : failure.message ?? t('errors.generic')}</FormAlert>
        )}
      </div>
    </section>
  );
};

const SettingsPage = () => {
  const { t } = useTranslation();
  const client = useQueryClient();
  const settings = useQuery({ queryKey: keys.settings, queryFn: api.settings });
  const form = useForm<Values>({ resolver: zodResolver(schema(t)) });
  useEffect(() => {
    if (settings.data) form.reset(settings.data as Values);
  }, [settings.data]);
  const dirty = form.formState.isDirty;
  useUnsavedGuard(dirty);

  const save = useMutation({
    mutationFn: (v: Values) => http.put<Settings>('/platform/settings', v),
    onSuccess: (data) => {
      form.reset(data as Values);
      toast.success(t('platform.settings.saved'));
      invalidatePlatform(client);
    },
    onError: (error) => void applyServerErrors(error, form.setError),
  });
  const submit = form.handleSubmit((v) => save.mutate(v));

  if (settings.isLoading)
    return (
      <div className="pp-page">
        <PageHeader title={t('platform.settings.title')} />
        <PageSkeleton variant="form" />
      </div>
    );
  if (settings.error || !settings.data)
    return (
      <div className="pp-page">
        <PageHeader title={t('platform.settings.title')} />
        <QueryError error={settings.error} onRetry={() => void settings.refetch()} />
      </div>
    );

  const url = settings.data.registrationUrl;
  return (
    <div className="pp-page">
      <PageHeader title={t('platform.settings.title')} />
      <form className="pp-form-group pp-form-narrow" onSubmit={submit} noValidate>
        <h2 className="pp-form-group__title">{t('platform.settings.rules')}</h2>
        <p className="pp-muted pp-flush">{t('form.allRequired')}</p>
        <NumberField control={form.control} name="gracePeriodDays" label={t('platform.settings.grace')} hint={t('platform.settings.graceHint')} min={0} max={30} suffix={t('platform.settings.days')} />
        <NumberField
          control={form.control}
          name="deletionRetentionDays"
          label={t('platform.settings.deletion')}
          hint={t('platform.settings.deletionHint')}
          min={30}
          max={365}
          suffix={t('platform.settings.days')}
        />
        <NumberField control={form.control} name="chatRetentionDays" label={t('platform.settings.chat')} hint={t('platform.settings.chatHint')} min={1} max={30} suffix={t('platform.settings.days')} />
        <StickyActionBar>
          <Button type="primary" size="large" htmlType="submit" disabled={!dirty} loading={save.isPending}>
            {t('platform.settings.save')}
          </Button>
        </StickyActionBar>
      </form>

      <section className="pp-form-group pp-form-narrow" aria-labelledby="pp-qr-title">
        <h2 className="pp-form-group__title" id="pp-qr-title">
          {t('platform.settings.qrTitle')}
        </h2>
        <div className="pp-qr-block">
          <QrPreview alt={t('platform.settings.qrAlt')} />
          <div className="pp-qr-block__text">
            {url && (
              <Typography.Text copyable={{ tooltips: [t('platform.common.copy'), t('platform.common.copied')] }} className="pp-break">
                {url}
              </Typography.Text>
            )}
            <p className="pp-muted pp-flush">{t('platform.settings.qrNote')}</p>
          </div>
        </div>
        <div className="pp-download-row">
          <DownloadButton url="/platform/settings/registration-qr?format=png" fileName="pulseport-gym-registration-qr.png" label={t('platform.settings.downloadPng')} block />
          <DownloadButton url="/platform/settings/registration-qr?format=pdf" fileName="pulseport-gym-registration-poster.pdf" label={t('platform.settings.downloadPdf')} block />
        </div>
      </section>

      <TestEmailSection />
    </div>
  );
};

export default SettingsPage;
