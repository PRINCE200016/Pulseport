import { useEffect, useMemo, useState } from 'react';
import { useNavigate, useLocation } from 'react-router-dom';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import type { TFunction } from 'i18next';
import { App, Button } from 'antd';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { ResponsiveSheet } from '../../components/ui/controls';
import { Section } from '../../components/ui/Page';
import { applyServerErrors, BirthDateField, DateField, SelectField, TextField } from '../../components/form/form';
import { isoToday } from '../../utils/format';
import { PAYMENT_MODES } from '../../components/receipt/ReceiptButton';
import { addDays, invalidateStaff, useOwnerBranches, usePlans, useStaff, type MemberDetail } from './api';
import { usePlanLimitModal } from './components';
import { endDateFor, planOptions, ReadOnlyEnd } from './RenewSheet';
import { NoPlansCard, PaymentFields, paymentOf, usePlanPricePrefill } from './MembershipFields';
import { phoneConflict, PhoneInUseNotice, type PhoneMatch } from './PhoneInUse';
import './staff.css';

const makeSchema = (t: TFunction, isOwner: boolean) =>
  z.object({
    fullName: z.string().trim().min(2, t('staff.edit.nameLength')).max(120, t('staff.edit.nameLength')),
    phone: z.string().trim().regex(/^[6-9]\d{9}$/, t('form.invalidPhone')),
    email: z.string().trim().min(1, t('form.required')).email(t('form.invalidEmail')).max(160),
    gender: z.enum(['MALE', 'FEMALE', 'OTHER']).nullable().optional(),
    dateOfBirth: z.string().nullable().optional(),
    branchId: isOwner
      ? z.number({ required_error: t('staff.add.branchRequired'), invalid_type_error: t('staff.add.branchRequired') })
      : z.number().nullable().optional(),
    // Every member starts with a membership (#3, D65)
    planId: z.number({ required_error: t('staff.form.planRequired'), invalid_type_error: t('staff.form.planRequired') }),
    startDate: z.string().nullable().optional(),
    amount: z.number().min(0).max(99999999.99).nullable().optional(),
    paymentMode: z.enum(PAYMENT_MODES).nullable().optional(),
  });
type AddValues = z.infer<ReturnType<typeof makeSchema>>;

/**
 * .../members/new: staff add one member (ACTIVE at once; the member sets a password from the
 * email). Owners choose the branch; a Branch Admin always adds to their own. The first membership
 * (plan, start, amount) is required, so no member is left without one (#3, D65).
 */
export const AddMemberSheet = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const navigate = useNavigate();
  const { search, state } = useLocation();
  // Converting an enquiry (M7.2): prefill from it, then mark it joined with the new member
  const fromEnquiry = (state as { fromEnquiry?: { id: number; name?: string; phone?: string; email?: string | null; branchId?: number } } | null)
    ?.fromEnquiry;
  const { isOwner, base } = useStaff();
  const client = useQueryClient();
  const planLimit = usePlanLimitModal();
  const branches = useOwnerBranches(isOwner);
  const today = isoToday();
  const close = () => navigate(`${base}/members${search}`);

  const schema = useMemo(() => makeSchema(t, isOwner), [t, isOwner]);
  const { control, handleSubmit, setError, setValue, formState } = useForm<AddValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      fullName: fromEnquiry?.name ?? '',
      phone: fromEnquiry?.phone ?? '',
      email: fromEnquiry?.email ?? '',
      gender: null,
      dateOfBirth: null,
      branchId: isOwner ? (fromEnquiry?.branchId ?? null) : null,
      planId: undefined,
      startDate: today,
      amount: null,
      paymentMode: 'CASH',
    },
  });
  const [branchId, planId, startDate, phone] = useWatch({ control, name: ['branchId', 'planId', 'startDate', 'phone'] });
  // The phone another member uses (#7): shown until the phone changes or staff save anyway
  const [conflict, setConflict] = useState<{ match: PhoneMatch; phone: string } | null>(null);
  // A Branch Admin's plan list is already scoped to their branch
  const plans = usePlans(branchId ?? undefined, !isOwner || branchId != null);
  const end = endDateFor(startDate || today, plans.data?.items.find((p) => p.id === planId));
  usePlanPricePrefill(plans.data?.items, planId, setValue, !!formState.dirtyFields.amount);
  const noPlans = plans.isSuccess && !plans.data.items.length;

  const save = useMutation({
    mutationFn: (v: AddValues & { confirmDuplicatePhone?: boolean }) =>
      http.post<MemberDetail>('/manage/members', {
        ...({
          fullName: v.fullName.trim(),
          phone: v.phone.trim(),
          email: v.email.trim(),
          gender: v.gender ?? undefined,
          dateOfBirth: v.dateOfBirth ?? undefined,
          branchId: v.branchId ?? undefined,
          membership: { planId: v.planId, startDate: v.startDate || undefined, ...paymentOf(v.amount, v.paymentMode) },
        } satisfies Schemas['CreateMemberRequest']),
        // D68, newer than docs/openapi.json
        ...(v.confirmDuplicatePhone ? { confirmDuplicatePhone: true } : {}),
      }),
    onSuccess: (member) => {
      if (fromEnquiry) {
        void http
          .patch(`/manage/enquiries/${fromEnquiry.id}/status`, { status: 'JOINED', memberId: member.id })
          .then(() => client.invalidateQueries({ queryKey: ['staff', 'enquiries'] }))
          .catch(() => undefined);
      }
      void message.success(t('staff.add.done', { name: member.fullName, code: member.memberCode }), 2.5);
      invalidateStaff(client);
    },
    onError: (error, v) => {
      const match = phoneConflict(error);
      if (match) return setConflict({ match, phone: v.phone.trim() });
      const apiError = applyServerErrors(error, setError, {
        toastOther: false,
        fieldMap: { membership: 'planId', 'membership.planId': 'planId', 'membership.startDate': 'startDate', 'membership.amount': 'amount' },
      });
      if (apiError.code === 'PLAN_LIMIT_REACHED') return void planLimit(apiError.message);
      if (!apiError.fieldErrors.length) void message.error(apiError.message ?? t('errors.generic'), 5);
    },
  });
  // After the render that turns `dirty` off, so the unsaved-changes guard lets the sheet go
  useEffect(() => {
    if (save.data) navigate(`${base}/members/${save.data.id}`);
  }, [save.data]);
  const submit = handleSubmit((v) => save.mutate(v));
  const saveAnyway = handleSubmit((v) => save.mutate({ ...v, confirmDuplicatePhone: true }));
  const activeBranches = (branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE');

  return (
    <ResponsiveSheet
      title={t('staff.add.title')}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} disabled={noPlans} onClick={submit}>
          {t('staff.add.submit')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={submit} noValidate>
        <p className="pp-muted">{t('staff.add.intro')}</p>
        {isOwner && (
          <SelectField
            control={control}
            name="branchId"
            label={t('staff.members.branch')}
            placeholder={t('staff.import.branchPlaceholder')}
            loading={branches.isLoading}
            options={activeBranches.map((b) => ({ value: b.id!, label: b.name }))}
          />
        )}
        <TextField control={control} name="fullName" label={t('staff.edit.name')} autoComplete="off" maxLength={120} />
        <TextField control={control} name="phone" label={t('staff.members.phone')} type="tel" inputMode="numeric" autoComplete="off" spellCheck={false} maxLength={10} />
        {conflict && conflict.phone === phone?.trim() && <PhoneInUseNotice match={conflict.match} onConfirm={saveAnyway} loading={save.isPending && !!save.variables?.confirmDuplicatePhone} />}
        <TextField control={control} name="email" label={t('staff.add.email')} hint={t('staff.add.emailHint')} type="email" inputMode="email" autoComplete="off" spellCheck={false} />
        <SelectField
          control={control}
          name="gender"
          label={t('staff.member.gender')}
          required={false}
          options={(['MALE', 'FEMALE', 'OTHER'] as const).map((g) => ({ value: g, label: t(`staff.gender.${g}`) }))}
        />
        <BirthDateField control={control} name="dateOfBirth" label={t('staff.member.dob')} required={false} />
        <Section title={t('staff.add.planGroup')}>
          {noPlans ? (
            <NoPlansCard />
          ) : (
            <div className="pp-form-stack">
              <SelectField
                control={control}
                name="planId"
                label={t('staff.plan.label')}
                options={planOptions(plans.data?.items, t)}
                loading={plans.isLoading}
                disabled={isOwner && branchId == null}
                placeholder={t('staff.plan.placeholder')}
                hint={isOwner && branchId == null ? t('staff.add.branchFirst') : t('staff.add.planHint')}
              />
              <DateField control={control} name="startDate" label={t('staff.approvals.start')} minDate={addDays(today, -30)} maxDate={addDays(today, 400)} />
              <ReadOnlyEnd end={end} />
              <PaymentFields control={control} />
            </div>
          )}
        </Section>
      </form>
    </ResponsiveSheet>
  );
};
