import { useEffect } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { Button } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import type { TFunction } from 'i18next';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import { ResponsiveSheet } from '../../components/ui/controls';
import { applyServerErrors, DateField, NumberField, SelectField, TextAreaField } from '../../components/form/form';
import { formatDate } from '../../utils/format';
import { api, handleActionError, invalidatePlatform, keys, periodEnd } from './api';
import { usePlanText } from './shared';
import './platform.css';

const schema = (t: TFunction) => {
  const required = { required_error: t('form.required'), invalid_type_error: t('form.required') };
  return z.object({
    planId: z.number(required),
    startDate: z.string().nullable().optional(),
    amountPaid: z.number(required).min(0, t('platform.renew.amountRule')).max(99999999.99, t('platform.renew.amountRule')),
    paymentNote: z.string().max(500).optional(),
  });
};
type Values = z.infer<ReturnType<typeof schema>>;

/** Record renewal (Design.md 8.2), a route-backed sheet over gym detail so Back closes it. */
const RenewSheet = () => {
  const { t } = useTranslation();
  const { gymId = '' } = useParams();
  const navigate = useNavigate();
  const client = useQueryClient();
  const planText = usePlanText();
  const gym = useQuery({ queryKey: keys.gym(gymId), queryFn: () => api.gym(gymId) });
  const plans = useQuery({ queryKey: [...keys.plans, 'active'], queryFn: () => api.plans(true) });
  const form = useForm<Values>({ resolver: zodResolver(schema(t)), defaultValues: { startDate: null, paymentNote: '' } });
  const close = () => navigate(`/platform/gyms/${gymId}`);

  const [planId, startDate] = form.watch(['planId', 'startDate']);
  const plan = plans.data?.items.find((p) => p.id === planId);
  const endDate = plan?.billingCycle && startDate ? periodEnd(startDate, plan.billingCycle) : null;

  const record = useMutation({
    mutationFn: (values: Values) =>
      http.post<Schemas['RecordSubscriptionResponse']>(`/platform/gyms/${gymId}/subscriptions`, {
        ...values,
        startDate: values.startDate || undefined,
        paymentNote: values.paymentNote?.trim() || undefined,
      }),
    onSuccess: (data) => {
      toast.success(t('platform.renew.done', { name: gym.data?.name, date: formatDate(data.subscription?.endDate) }));
      invalidatePlatform(client);
    },
    onError: (error) => {
      const apiError = toApiError(error);
      if (apiError.fieldErrors.length) applyServerErrors(error, form.setError);
      else if (apiError.code === 'PLAN_LIMIT_REACHED') form.setError('planId', { type: 'server', message: apiError.message }, { shouldFocus: true });
      else handleActionError(error, client);
    },
  });

  // Close after the render that clears `dirty`, so the unsaved-changes guard lets it through
  useEffect(() => {
    if (record.isSuccess) close();
  }, [record.isSuccess]);

  const submit = form.handleSubmit((v) => record.mutate(v));
  return (
    <ResponsiveSheet
      title={gym.data?.name ? t('platform.renew.titleFor', { name: gym.data.name }) : t('platform.renew.action')}
      onClose={close}
      dirty={form.formState.isDirty && !record.isSuccess}
      footer={
        <Button type="primary" size="large" loading={record.isPending} onClick={submit}>
          {t('platform.renew.action')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={submit} noValidate>
        <SelectField
          control={form.control}
          name="planId"
          label={t('platform.renew.plan')}
          loading={plans.isLoading}
          options={(plans.data?.items ?? []).map(planText.option)}
          placeholder={t('platform.renew.choosePlan')}
        />
        <DateField control={form.control} name="startDate" label={t('platform.renew.startDate')} hint={t('platform.renew.startHint')} required={false} />
        {endDate && (
          <p className="pp-muted pp-flush" aria-live="polite">
            {t('platform.renew.endsOn', { date: formatDate(endDate) })}
          </p>
        )}
        <NumberField control={form.control} name="amountPaid" label={t('platform.renew.amount')} min={0} step={1} decimal prefix="₹" />
        <TextAreaField control={form.control} name="paymentNote" label={t('platform.renew.note')} hint={t('platform.renew.noteHint')} required={false} maxLength={500} />
        <button type="submit" hidden />
      </form>
    </ResponsiveSheet>
  );
};

export default RenewSheet;
