import { useEffect, useState } from 'react';
import { useNavigate, useOutletContext, useParams, useLocation } from 'react-router-dom';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { App, Button } from 'antd';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { ResponsiveSheet } from '../../components/ui/controls';
import { EmptyState, PageSkeleton } from '../../components/ui/Page';
import { applyServerErrors, DateField, SelectField, TextAreaField } from '../../components/form/form';
import { isoToday } from '../../utils/format';
import { addDays, invalidateStaff, usePlans, useStaff } from './api';
import { usePlanLimitModal } from './components';
import type { ApprovalsOutlet } from './ApprovalsPage';
import { endDateFor, membershipSchema, planOptions, ReadOnlyEnd, type MembershipForm } from './RenewSheet';
import { NoPlansCard, PaymentFields, paymentOf, usePlanPricePrefill } from './MembershipFields';
import './staff.css';

/** .../approvals/:memberId/approve (Design.md 8.4): plan, start date, amount and notes. */
export const ApproveSheet = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const { memberId = '' } = useParams();
  const { search } = useLocation();
  const navigate = useNavigate();
  const { base } = useStaff();
  const client = useQueryClient();
  const planLimit = usePlanLimitModal();
  const { items, isLoading, remove } = useOutletContext<ApprovalsOutlet>();
  const member = items.find((i) => String(i.id) === memberId);
  const plans = usePlans(member?.branchId, !!member);
  const today = isoToday();
  const close = () => navigate(`${base}/approvals${search}`);
  // The member was decided elsewhere: nothing left to save here
  const [gone, setGone] = useState(false);

  const { control, handleSubmit, setError, setValue, formState } = useForm<MembershipForm>({
    resolver: zodResolver(membershipSchema(t)),
    defaultValues: { startDate: today, amount: null, paymentMode: 'CASH', notes: '' },
  });
  const [planId, startDate] = useWatch({ control, name: ['planId', 'startDate'] });
  const end = endDateFor(startDate || today, plans.data?.items.find((p) => p.id === planId));
  // Amount follows the plan price unless staff type their own (#3)
  usePlanPricePrefill(plans.data?.items, planId, setValue, !!formState.dirtyFields.amount);
  const noPlans = plans.isSuccess && !plans.data.items.length;

  const approve = useMutation({
    mutationFn: (values: MembershipForm) =>
      http.patch<Schemas['MemberDecisionDto']>(`/manage/approvals/${memberId}/approve`, {
        planId: values.planId,
        startDate: values.startDate || undefined,
        ...paymentOf(values.amount, values.paymentMode),
        notes: values.notes || undefined,
      }),
    onSuccess: (decision) => {
      void message.success(t('staff.approvals.approved', { name: decision.fullName, code: decision.memberCode }), 2.5);
      remove(Number(memberId));
      invalidateStaff(client);
    },
    onError: (error) => {
      const apiError = applyServerErrors(error, setError, { toastOther: false });
      if (apiError.fieldErrors.length) return;
      if (apiError.code === 'PLAN_LIMIT_REACHED') return void planLimit(apiError.message);
      void message.error(apiError.code === 'NOT_FOUND' ? t('staff.approvals.gone') : apiError.message ?? t('errors.generic'), 5);
      if (apiError.code === 'INVALID_STATUS_TRANSITION' || apiError.code === 'NOT_FOUND') {
        remove(Number(memberId));
        invalidateStaff(client);
        setGone(true);
      }
    },
  });
  // After the render that turns `dirty` off, so the unsaved-changes guard lets the sheet go
  useEffect(() => {
    if (approve.isSuccess || gone) close();
  }, [approve.isSuccess, gone]);
  const submit = handleSubmit((values) => approve.mutate(values));

  return (
    <ResponsiveSheet
      title={member ? t('staff.approvals.approveTitle', { name: member.fullName }) : t('staff.approvals.approve')}
      onClose={close}
      dirty={formState.isDirty && !approve.isSuccess && !gone}
      footer={
        member && (
          <Button type="primary" size="large" loading={approve.isPending} disabled={noPlans} onClick={submit}>
            {t('staff.approvals.approve')}
          </Button>
        )
      }
    >
      {isLoading ? (
        <PageSkeleton variant="form" />
      ) : !member ? (
        <EmptyState title={t('staff.approvals.gone')} />
      ) : noPlans ? (
        <NoPlansCard />
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <SelectField
            control={control}
            name="planId"
            label={t('staff.plan.label')}
            options={planOptions(plans.data?.items, t)}
            loading={plans.isLoading}
            placeholder={t('staff.plan.placeholder')}
          />
          <DateField
            control={control}
            name="startDate"
            label={t('staff.approvals.start')}
            hint={t('staff.approvals.startHint')}
            minDate={addDays(today, -30)}
            maxDate={addDays(today, 90)}
          />
          <ReadOnlyEnd end={end} />
          <PaymentFields control={control} />
          <TextAreaField control={control} name="notes" label={t('staff.form.notes')} required={false} maxLength={500} />
        </form>
      )}
    </ResponsiveSheet>
  );
};
