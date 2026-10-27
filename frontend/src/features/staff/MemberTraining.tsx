import { useEffect } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { App, Button, Progress } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { ResponsiveSheet } from '../../components/ui/controls';
import { StatusTag } from '../../components/StatusTag';
import { applyServerErrors, DateField, NumberField, SelectField } from '../../components/form/form';
import { formatCurrency, formatDay, isoToday } from '../../utils/format';
import { addDays, useMember, useStaff } from './api';
import { trainingKeys, usePtPackages, useTrainers } from './TrainingPage';
import './staff.css';

export type MemberPtPackage = Schemas['MemberPtPackageDto'];

/** Sessions left on a package as "7 of 10 sessions left". */
export const PtProgress = ({ pkg }: { pkg: MemberPtPackage }) => {
  const { t } = useTranslation();
  const left = pkg.sessionsLeft ?? 0;
  return (
    <div className="pp-pt-progress">
      <Progress
        percent={Math.round(((pkg.sessionsUsed ?? 0) / Math.max(1, pkg.sessionsTotal ?? 1)) * 100)}
        showInfo={false}
        strokeColor="var(--pp-primary)"
        aria-hidden="true"
      />
      <span>{t('staff.training.left', { left, total: pkg.sessionsTotal })}</span>
    </div>
  );
};

/** The member's PT packages on the membership tab, with Log session and Sell package (M7.5). */
export const MemberTraining = ({ memberId }: { memberId: number }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { message } = App.useApp();
  const client = useQueryClient();
  // A freeze moves the packages' dates and blocks logging on frozen days (D67)
  const freeze = useMember(String(memberId)).data?.freeze;
  const today = isoToday();
  const frozenToday = !!(freeze?.startDate && freeze.endDate && freeze.startDate <= today && today <= freeze.endDate);
  const query = useQuery({
    queryKey: trainingKeys.member(String(memberId)),
    queryFn: () => http.get<MemberPtPackage[]>(`/manage/members/${memberId}/pt-packages`),
  });
  const log = useMutation({
    mutationFn: (id: number) => http.post<MemberPtPackage>(`/manage/member-pt-packages/${id}/sessions`, {}),
    onSuccess: (p) => {
      void message.success(t('staff.training.logged', { left: p.sessionsLeft }), 2.5);
      void client.invalidateQueries({ queryKey: ['staff', 'training'] });
    },
    onError: (error) => void message.error(applyServerErrors(error, () => undefined, { toastOther: false }).message ?? t('errors.generic'), 5),
  });
  return (
    <Section
      title={t('staff.training.memberTitle')}
      id="pp-member-pt"
      action={
        <Button icon={<PlusOutlined />} onClick={() => navigate('pt')}>
          {t('staff.training.sell')}
        </Button>
      }
    >
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : !query.data?.length ? (
        <p className="pp-muted">{t('staff.training.noMemberPackages')}</p>
      ) : (
        <ul className="pp-staff-list">
          {freeze?.startDate && freeze.endDate && (
            <li className="pp-muted pp-pt-freeze" role="note">
              {t('staff.training.freezeHint', { from: formatDay(freeze.startDate), to: formatDay(freeze.endDate) })}
            </li>
          )}
          {query.data.map((p) => (
            <li key={p.id} className="pp-surface pp-staff-card">
              <div className="pp-staff-card__top">
                <span className="pp-staff-card__title">{p.packageName}</span>
                <StatusTag status={p.expired ? 'EXPIRED' : p.status === 'COMPLETED' ? 'DONE' : (p.status ?? 'ACTIVE')} />
              </div>
              <PtProgress pkg={p} />
              <p className="pp-staff-card__meta">
                {[
                  p.trainerName,
                  t('staff.training.validUntil', { date: formatDay(p.endDate) }),
                  p.lastSession ? t('staff.training.lastSession', { date: formatDay(p.lastSession) }) : null,
                  formatCurrency(p.amount),
                ]
                  .filter(Boolean)
                  .join(' · ')}
              </p>
              {p.status === 'ACTIVE' && !p.expired && (p.sessionsLeft ?? 0) > 0 && (
                <div className="pp-staff-card__actions">
                  <Button
                    type="primary"
                    disabled={frozenToday}
                    title={frozenToday ? t('staff.training.frozenToday') : undefined}
                    loading={log.isPending && log.variables === p.id}
                    onClick={() => log.mutate(p.id!)}
                  >
                    {t('staff.training.logSession')}
                  </Button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </Section>
  );
};

const sellSchema = z.object({
  packageId: z.number({ required_error: 'required', invalid_type_error: 'required' }),
  trainerId: z.number().nullable().optional(),
  startDate: z.string().nullable().optional(),
  amount: z.number().min(0).nullable().optional(),
});
type SellForm = z.infer<typeof sellSchema>;

/** .../members/:id/pt: sell a PT package with an optional trainer; the amount defaults to the price. */
export const SellPtSheet = () => {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const { base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const member = useMember(id);
  const packages = usePtPackages();
  const trainers = useTrainers();
  const today = isoToday();
  const close = () => navigate(`${base}/members/${id}?tab=membership`);
  const { control, handleSubmit, setError, setValue, formState } = useForm<SellForm>({
    resolver: zodResolver(sellSchema),
    defaultValues: { packageId: undefined, trainerId: null, startDate: today, amount: null },
  });
  const packageId = useWatch({ control, name: 'packageId' });
  const chosen = packages.data?.find((p) => p.id === packageId);
  useEffect(() => {
    if (chosen) setValue('amount', chosen.price ?? null);
  }, [chosen, setValue]);
  const save = useMutation({
    mutationFn: (v: SellForm) =>
      http.post<MemberPtPackage>(`/manage/members/${id}/pt-packages`, {
        packageId: v.packageId,
        trainerId: v.trainerId ?? undefined,
        startDate: v.startDate || undefined,
        amount: v.amount ?? undefined,
      }),
    onSuccess: () => {
      void message.success(t('staff.training.soldToast'), 2.5);
      void client.invalidateQueries({ queryKey: ['staff', 'training'] });
    },
    onError: (error) => applyServerErrors(error, setError),
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);
  const submit = handleSubmit((v) => save.mutate(v));
  const activeTrainers = (trainers.data ?? []).filter((tr) => tr.active && (!member.data?.branchId || tr.branchId === member.data.branchId));
  return (
    <ResponsiveSheet
      title={t('staff.training.sellTitle', { name: member.data?.fullName ?? '' })}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
          {t('staff.training.sell')}
        </Button>
      }
    >
      {packages.isLoading ? (
        <PageSkeleton variant="form" />
      ) : !packages.data?.some((p) => p.active) ? (
        <p className="pp-muted">{t('staff.training.noPackagesOwner')}</p>
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <SelectField
            control={control}
            name="packageId"
            label={t('staff.training.package')}
            placeholder={t('staff.training.choosePackage')}
            options={(packages.data ?? []).filter((p) => p.active).map((p) => ({
              value: p.id!,
              label: `${p.name} · ${t('staff.training.packageLine', { sessions: p.sessions, days: p.validityDays })} · ${formatCurrency(p.price)}`,
            }))}
          />
          <SelectField
            control={control}
            name="trainerId"
            label={t('staff.training.trainer')}
            required={false}
            allowClear
            placeholder={t('staff.training.chooseTrainer')}
            options={activeTrainers.map((tr) => ({ value: tr.id!, label: tr.name ?? '' }))}
          />
          <DateField control={control} name="startDate" label={t('staff.training.start')} minDate={addDays(today, -30)} />
          <NumberField control={control} name="amount" label={t('staff.training.amount')} min={0} decimal prefix="₹" hint={t('staff.training.amountHint')} />
          {chosen && (
            <p className="pp-freeze-preview">{t('staff.training.until', { date: formatDay(addDays(today, (chosen.validityDays ?? 1) - 1)) })}</p>
          )}
        </form>
      )}
    </ResponsiveSheet>
  );
};
