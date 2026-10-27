import { useEffect, useState } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { App, Button } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { ResponsiveSheet } from '../../components/ui/controls';
import { PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { applyServerErrors } from '../../components/form/form';
import { formatCurrency, formatDay } from '../../utils/format';
import { PAYMENT_MODES } from '../../components/receipt/ReceiptButton';
import { invalidateStaff, staffKeys, type Membership, type MemberRenewalDue } from './api';
import { usePlanLimitModal } from './components';
import { PaymentFields } from './MembershipFields';
import { RenewSheet } from './RenewSheet';
import './staff.css';

/** GET .../memberships/renew-same/preview (D66): what a same-plan renewal would do now. */
export interface RenewSamePreview {
  planId: number;
  planName: string;
  price: number;
  startDate: string;
  endDate: string;
}

const schema = z.object({
  amount: z.number().min(0).max(99999999.99).nullable().optional(),
  paymentMode: z.enum(PAYMENT_MODES).nullable().optional(),
});
type RenewSameForm = z.infer<typeof schema>;

/**
 * The renewal can't be on the same plan (no earlier membership, plan no longer offered, plan of
 * another branch, member not active): the full Renew sheet takes over, as agreed for #9.
 */
const needsFullForm = (error: unknown) => {
  const status = toApiError(error).status;
  return status === 422 || status === 400;
};

/**
 * Renew on the same plan (#9): the plan, price and dates from the preview, the amount paid
 * prefilled with the plan's current price, and one tap to confirm. "Choose another plan" opens the
 * full Renew sheet.
 */
export const RenewSameSheet = ({
  memberId,
  name,
  onClose,
  onChoosePlan,
}: {
  memberId: number;
  name: string;
  onClose: () => void;
  onChoosePlan: () => void;
}) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const planLimit = usePlanLimitModal();
  const preview = useQuery({
    queryKey: staffKeys.renewSame(memberId),
    queryFn: () => http.get<RenewSamePreview>(`/manage/members/${memberId}/memberships/renew-same/preview`),
    retry: false,
    gcTime: 0,
  });
  const { control, handleSubmit, setError, reset, formState } = useForm<RenewSameForm>({
    resolver: zodResolver(schema),
    defaultValues: { amount: null, paymentMode: 'CASH' },
  });
  const price = preview.data ? Number(preview.data.price) : null;
  useEffect(() => {
    if (price != null) reset({ amount: price, paymentMode: 'CASH' });
  }, [price, reset]);

  // The field error (plan of another branch) says more than the 400's general message
  const fallBack = (error: unknown) => {
    const apiError = toApiError(error);
    void message.info(apiError.fieldErrors[0]?.message ?? apiError.message ?? t('staff.renewSame.choosePlan'), 5);
    onChoosePlan();
  };
  useEffect(() => {
    if (preview.error && needsFullForm(preview.error)) fallBack(preview.error);
    // fallBack is recreated each render; the error alone decides
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [preview.error]);

  const save = useMutation({
    // The amount is sent only when staff changed it (else the server takes the plan's current
    // price); a payment above 0 carries its mode (#4)
    mutationFn: (values: RenewSameForm) => {
      const changed = values.amount != null && values.amount !== price;
      const paid = changed ? values.amount! : (price ?? 0);
      return http.post<Membership>(`/manage/members/${memberId}/memberships/renew-same`, {
        ...(changed ? { amount: values.amount } : {}),
        ...(paid > 0 ? { paymentMode: values.paymentMode ?? 'CASH' } : {}),
      });
    },
    onSuccess: (saved) => {
      void message.success(t('staff.renew.done', { date: formatDay(saved.endDate) }), 2.5);
      invalidateStaff(client);
      onClose();
    },
    onError: (error) => {
      const apiError = applyServerErrors(error, setError, { toastOther: false });
      if (apiError.fieldErrors.some((f) => f.field === 'amount')) return;
      if (apiError.code === 'PLAN_LIMIT_REACHED') planLimit(apiError.message);
      else if (needsFullForm(error)) fallBack(error);
      else void message.error(apiError.message ?? t('errors.generic'), 5);
    },
  });
  const submit = handleSubmit((v) => save.mutate(v));
  const amount = useWatch({ control, name: 'amount' });

  return (
    <ResponsiveSheet
      title={t('staff.renew.titleFor', { name })}
      onClose={onClose}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        preview.data && (
          <>
            <Button size="large" onClick={onChoosePlan}>
              {t('staff.renewSame.otherPlan')}
            </Button>
            <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
              {amount != null ? t('staff.renewSame.submitFor', { amount: formatCurrency(amount) }) : t('staff.renewSame.submit')}
            </Button>
          </>
        )
      }
    >
      {preview.isLoading || (preview.error && needsFullForm(preview.error)) ? (
        <PageSkeleton variant="form" />
      ) : preview.error ? (
        <QueryError error={preview.error} onRetry={() => void preview.refetch()} />
      ) : preview.data ? (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <dl className="pp-surface pp-renew-same">
            <div>
              <dt>{t('staff.plan.label')}</dt>
              <dd>{preview.data.planName}</dd>
            </div>
            <div>
              <dt>{t('staff.renewSame.price')}</dt>
              <dd>{formatCurrency(preview.data.price)}</dd>
            </div>
            <div>
              <dt>{t('staff.renewSame.dates')}</dt>
              <dd>{t('staff.renewSame.fromTo', { start: formatDay(preview.data.startDate), end: formatDay(preview.data.endDate) })}</dd>
            </div>
          </dl>
          <PaymentFields control={control} />
        </form>
      ) : null}
    </ResponsiveSheet>
  );
};

/**
 * The renew sheets of a renewals list: "Renew same plan" opens the quick sheet, "Other plan" (or a
 * fallback from it) the full Renew sheet. Shared by Renewals and the dashboard.
 */
export const useRenewSheets = () => {
  const [open, setOpen] = useState<{ row: MemberRenewalDue; same: boolean } | null>(null);
  const close = () => setOpen(null);
  const sheet = !open ? null : open.same ? (
    <RenewSameSheet
      memberId={open.row.memberId!}
      name={open.row.fullName ?? ''}
      onClose={close}
      onChoosePlan={() => setOpen({ row: open.row, same: false })}
    />
  ) : (
    <RenewSheet memberId={String(open.row.memberId)} onClose={close} />
  );
  return {
    renewSame: (row: MemberRenewalDue) => setOpen({ row, same: true }),
    renew: (row: MemberRenewalDue) => setOpen({ row, same: false }),
    sheet,
  };
};
