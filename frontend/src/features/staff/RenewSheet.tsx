import { useNavigate, useParams } from 'react-router-dom';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { App, Button } from 'antd';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { http } from '../../api/http';
import { ResponsiveSheet } from '../../components/ui/controls';
import { PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { applyServerErrors, DateField, SelectField, TextAreaField } from '../../components/form/form';
import { PAYMENT_MODES } from '../../components/receipt/ReceiptButton';
import { formatCurrency, formatDay, isoToday } from '../../utils/format';
import { addDays, invalidateStaff, useMember, usePlans, useStaff, type Membership, type MembershipPlan } from './api';
import { usePlanLimitModal } from './components';
import { PaymentFields, paymentOf, usePlanPricePrefill } from './MembershipFields';
import './staff.css';

/** Shared by approve and renew: plan required, the rest optional (Design.md 13.2.6). */
export const membershipSchema = (t: TFunction) =>
  z.object({
    planId: z.number({ required_error: t('staff.form.planRequired'), invalid_type_error: t('staff.form.planRequired') }),
    startDate: z.string().nullable().optional(),
    amount: z.number().min(0).max(99999999.99).nullable().optional(),
    paymentMode: z.enum(PAYMENT_MODES).nullable().optional(),
    notes: z.string().max(500).optional(),
  });
export type MembershipForm = z.infer<ReturnType<typeof membershipSchema>>;

export const planOptions = (plans: MembershipPlan[] | undefined, t: TFunction) =>
  (plans ?? []).map((p) => ({
    value: p.id!,
    label: t('staff.plan.option', { name: p.name, days: p.durationDays, price: formatCurrency(p.price) }),
  }));

/** Inclusive end date: start + duration - 1 (Design.md 13.2.6). */
export const endDateFor = (start: string | null | undefined, plan: MembershipPlan | undefined) =>
  start && plan?.durationDays ? addDays(start, plan.durationDays - 1) : null;

/** Renew membership sheet (Design.md 8.4), used from member detail, renewals and the dashboard. */
export const RenewSheet = ({ memberId, onClose }: { memberId: string; onClose: () => void }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const planLimit = usePlanLimitModal();
  const member = useMember(memberId);
  const plans = usePlans(member.data?.branchId, !!member.data);
  const { control, handleSubmit, setError, setValue, formState } = useForm<MembershipForm>({
    resolver: zodResolver(membershipSchema(t)),
    defaultValues: { startDate: null, amount: null, paymentMode: 'CASH', notes: '' },
  });
  const [planId, startDate] = useWatch({ control, name: ['planId', 'startDate'] });
  const plan = plans.data?.items.find((p) => p.id === planId);
  const today = isoToday();
  const paidUntil = member.data?.paidUntil;
  const effectiveStart = startDate || (paidUntil && paidUntil >= today ? addDays(paidUntil, 1) : today);
  const end = endDateFor(effectiveStart, plan);
  usePlanPricePrefill(plans.data?.items, planId, setValue, !!formState.dirtyFields.amount);

  const save = useMutation({
    mutationFn: (values: MembershipForm) =>
      http.post<Membership>(`/manage/members/${memberId}/memberships`, {
        planId: values.planId,
        startDate: values.startDate || undefined,
        ...paymentOf(values.amount, values.paymentMode),
        notes: values.notes || undefined,
      }),
    onSuccess: (saved) => {
      void message.success(t('staff.renew.done', { date: formatDay(saved.endDate) }), 2.5);
      invalidateStaff(client);
      onClose();
    },
    onError: (error) => {
      const apiError = applyServerErrors(error, setError, { toastOther: false });
      if (apiError.fieldErrors.length) return;
      if (apiError.code === 'PLAN_LIMIT_REACHED') planLimit(apiError.message);
      else if (apiError.code === 'INVALID_STATUS_TRANSITION') void message.error(t('staff.renew.inactive'), 5);
      else void message.error(apiError.message ?? t('errors.generic'), 5);
    },
  });

  return (
    <ResponsiveSheet
      title={member.data ? t('staff.renew.titleFor', { name: member.data.fullName }) : t('staff.renew.title')}
      onClose={onClose}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={handleSubmit((v) => save.mutate(v))}>
          {t('staff.renew.submit')}
        </Button>
      }
    >
      {member.isLoading ? (
        <PageSkeleton variant="form" />
      ) : member.error ? (
        <QueryError error={member.error} onRetry={() => void member.refetch()} />
      ) : (
        <form className="pp-form-stack" onSubmit={handleSubmit((v) => save.mutate(v))} noValidate>
          <SelectField
            control={control}
            name="planId"
            label={t('staff.plan.label')}
            options={planOptions(plans.data?.items, t)}
            loading={plans.isLoading}
            placeholder={t('staff.plan.placeholder')}
            hint={plans.data && !plans.data.items.length ? t('staff.plan.none') : undefined}
          />
          <DateField
            control={control}
            name="startDate"
            label={t('staff.renew.start')}
            required={false}
            hint={paidUntil && paidUntil >= today ? t('staff.renew.startHintRenew') : t('staff.renew.startHintToday')}
            minDate={addDays(today, -30)}
            maxDate={addDays(today, 400)}
          />
          <ReadOnlyEnd end={end} />
          <PaymentFields control={control} />
          <TextAreaField control={control} name="notes" label={t('staff.form.notes')} required={false} maxLength={500} />
        </form>
      )}
    </ResponsiveSheet>
  );
};

export const ReadOnlyEnd = ({ end }: { end: string | null }) => {
  const { t } = useTranslation();
  return (
    <div className="pp-field">
      <span className="pp-field__label">{t('staff.form.endDate')}</span>
      <span className="pp-staff-readonly" aria-live="polite">
        {end ? formatDay(end) : t('staff.form.endPending')}
      </span>
    </div>
  );
};

/** Route-backed: .../members/:id/renew, Back closes it. */
export const RenewRoute = () => {
  const { id = '' } = useParams();
  const navigate = useNavigate();
  const { base } = useStaff();
  return <RenewSheet memberId={id} onClose={() => navigate(`${base}/members/${id}?tab=membership`)} />;
};
