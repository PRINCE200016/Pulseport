import { useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useWatch, type Control, type FieldValues, type Path, type PathValue, type UseFormSetValue } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { NumberField, SelectField } from '../../components/form/form';
import { PAYMENT_MODES, type PaymentMode } from '../../components/receipt/ReceiptButton';
import type { MembershipPlan } from './api';
import { useStaff } from './api';
import './staff.css';

/**
 * Prefills the amount with the chosen plan's price (#3). Once staff type their own amount it is
 * left alone; choosing another plan prefills again only while the amount is still untouched.
 */
export const usePlanPricePrefill = <T extends FieldValues & { amount?: number | null }>(
  plans: MembershipPlan[] | undefined,
  planId: number | null | undefined,
  setValue: UseFormSetValue<T>,
  amountEdited: boolean,
) => {
  const price = plans?.find((p) => p.id === planId)?.price;
  useEffect(() => {
    if (planId == null || amountEdited || price == null) return;
    setValue('amount' as Path<T>, Number(price) as PathValue<T, Path<T>>, { shouldDirty: false });
  }, [planId, price, amountEdited, setValue]);
};

/**
 * The payment part of a membership request (#4, D70): an amount above 0 is a payment and carries
 * its mode (Cash unless chosen); 0 or none is no payment, so no mode is sent.
 */
export const paymentOf = (amount: number | null | undefined, mode: PaymentMode | null | undefined) => ({
  amount: amount ?? undefined,
  paymentMode: amount != null && amount > 0 ? (mode ?? 'CASH') : undefined,
});

/**
 * What the member paid for the membership, and how (#4). One place for Approve, Add member and
 * Renew; the server numbers the receipt.
 */
export const PaymentFields = <T extends FieldValues>({ control }: { control: Control<T> }) => {
  const { t } = useTranslation();
  const amount = useWatch({ control, name: 'amount' as Path<T> }) as number | null | undefined;
  return (
    <>
      <NumberField
        control={control}
        name={'amount' as Path<T>}
        label={t('staff.form.amount')}
        hint={t('staff.payment.amountHint')}
        required={false}
        min={0}
        step={100}
        decimal
        prefix="₹"
      />
      {amount != null && amount > 0 && (
        <SelectField
          control={control}
          name={'paymentMode' as Path<T>}
          label={t('staff.payment.mode')}
          required={false}
          options={PAYMENT_MODES.map((m) => ({ value: m, label: t(`receipt.mode.${m}`) }))}
        />
      )}
    </>
  );
};

/** No active membership plan for this branch: the owner can create one, a branch admin asks the owner (#3). */
export const NoPlansCard = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  return (
    <div className="pp-surface pp-no-plans" role="status">
      <p className="pp-no-plans__title">{t('staff.noPlans.title')}</p>
      <p className="pp-muted">{isOwner ? t('staff.noPlans.owner') : t('staff.noPlans.branch')}</p>
      {isOwner && (
        <Link to="/owner/plans/new" className="pp-button-link pp-pressable">
          {t('staff.noPlans.create')}
        </Link>
      )}
    </div>
  );
};
