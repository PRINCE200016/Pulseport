import { Suspense, useEffect, useMemo, useState } from 'react';
import { Outlet, useNavigate, useParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import dayjs from 'dayjs';
import { App, Button, DatePicker, Segmented } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { EmptyState, PageHeader, PageSkeleton, Section, StatCard, StatGrid } from '../../components/ui/Page';
import { QueryError, useIsCompact } from '../../components/ui/data';
import { ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { StatusTag } from '../../components/StatusTag';
import { Stagger } from '../../components/motion/motion';
import { FeatureGate } from '../../components/plans/features';
import { applyServerErrors, CheckboxField, NumberField, SelectField, TextField } from '../../components/form/form';
import { useUrlState } from '../../hooks/useUrlState';
import { formatCurrency, formatNumber } from '../../utils/format';
import { useOwnerBranches, useStaff } from './api';
import { BranchScope } from './components';
import './staff.css';

export type Trainer = Schemas['TrainerDto'];
export type PtPackage = Schemas['PtPackageDto'];
type Summary = Schemas['TrainerSummaryDto'];

export const trainingKeys = {
  trainers: (branchId: string) => ['staff', 'training', 'trainers', branchId] as const,
  packages: ['staff', 'training', 'packages'] as const,
  summary: (month: string, branchId: string) => ['staff', 'training', 'summary', month, branchId] as const,
  member: (id: string) => ['staff', 'training', 'member', id] as const,
};

export const useTrainers = (branchId = '') =>
  useQuery({ queryKey: trainingKeys.trainers(branchId), queryFn: () => http.get<Trainer[]>('/manage/trainers', { branchId }) });
export const usePtPackages = () =>
  useQuery({ queryKey: trainingKeys.packages, queryFn: () => http.get<PtPackage[]>('/manage/pt-packages') });

const TABS = ['trainers', 'packages', 'summary'] as const;

/** Personal training (M7.5): trainers, PT packages and the month's trainer summary. */
export const TrainingPage = () => (
  <FeatureGate feature="PERSONAL_TRAINING">
    <Training />
  </FeatureGate>
);

const Training = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const compact = useIsCompact();
  const navigate = useNavigate();
  const { values, set } = useUrlState(['tab', 'branchId'] as const);
  const tab = (TABS as readonly string[]).includes(values.tab) ? values.tab : 'trainers';
  const branchId = isOwner ? values.branchId : '';
  const add =
    tab === 'trainers' ? (
      <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate('trainers/new')}>
        {t('staff.training.addTrainer')}
      </Button>
    ) : tab === 'packages' && isOwner ? (
      <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate('packages/new')}>
        {t('staff.training.addPackage')}
      </Button>
    ) : null;

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.training.title')} subtitle={t('staff.training.subtitle')} actions={compact ? undefined : add} />
      <div className="pp-scroll-x">
        <Segmented
          value={tab}
          onChange={(v) => set({ tab: v === 'trainers' ? null : String(v) })}
          options={TABS.map((k) => ({ value: k, label: t(`staff.training.tabs.${k}`) }))}
        />
      </div>
      {tab !== 'packages' && <BranchScope />}
      {tab === 'trainers' && <TrainersList branchId={branchId} />}
      {tab === 'packages' && <PackagesList />}
      {tab === 'summary' && <TrainerSummary branchId={branchId} />}
      {compact && add && <StickyActionBar>{add}</StickyActionBar>}
      <Suspense fallback={null}>
        <Outlet />
      </Suspense>
    </div>
  );
};

const TrainersList = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const navigate = useNavigate();
  const query = useTrainers(branchId);
  if (query.isLoading) return <PageSkeleton variant="list" />;
  if (query.error) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  if (!query.data?.length) return <EmptyState title={t('staff.training.noTrainers')} description={t('staff.training.noTrainersHint')} />;
  return (
    <Stagger as="ul" className="pp-card-list__items">
      {query.data.map((tr) => (
        <article key={tr.id} className="pp-list-card">
          <button type="button" className="pp-list-card__body pp-pressable pp-plain-button" onClick={() => navigate(`trainers/${tr.id}`)}>
            <span className="pp-list-card__top">
              <span className="pp-list-card__title">{tr.name}</span>
              <StatusTag status={tr.active ? 'ACTIVE' : 'INACTIVE'} />
            </span>
            <span className="pp-list-card__meta">{[tr.speciality, isOwner ? tr.branchName : null].filter(Boolean).join(' · ')}</span>
            <span className="pp-list-card__key">{t('staff.training.commission', { value: formatNumber(tr.commissionPercent) })}</span>
          </button>
        </article>
      ))}
    </Stagger>
  );
};

const PackagesList = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const navigate = useNavigate();
  const query = usePtPackages();
  if (query.isLoading) return <PageSkeleton variant="list" />;
  if (query.error) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  if (!query.data?.length)
    return <EmptyState title={t('staff.training.noPackages')} description={isOwner ? t('staff.training.noPackagesOwner') : t('staff.training.noPackagesStaff')} />;
  return (
    <Stagger as="ul" className="pp-card-list__items">
      {query.data.map((p) => (
        <article key={p.id} className="pp-list-card">
          <button
            type="button"
            className="pp-list-card__body pp-pressable pp-plain-button"
            disabled={!isOwner}
            onClick={() => navigate(`packages/${p.id}`)}
          >
            <span className="pp-list-card__top">
              <span className="pp-list-card__title">{p.name}</span>
              <StatusTag status={p.active ? 'ACTIVE' : 'INACTIVE'} />
            </span>
            <span className="pp-list-card__meta">
              {t('staff.training.packageLine', { sessions: p.sessions, days: p.validityDays })}
            </span>
            <span className="pp-list-card__key">{formatCurrency(p.price)}</span>
          </button>
        </article>
      ))}
    </Stagger>
  );
};

const TrainerSummary = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const [month, setMonth] = useState(dayjs().format('YYYY-MM'));
  const query = useQuery({
    queryKey: trainingKeys.summary(month, branchId),
    queryFn: () => http.get<Summary>('/manage/trainers/summary', { month, branchId }),
  });
  const s = query.data;
  return (
    <>
      <div className="pp-field pp-month-field">
        <label className="pp-field__label" htmlFor="pp-training-month">
          {t('staff.training.month')}
        </label>
        <DatePicker
          id="pp-training-month"
          picker="month"
          value={dayjs(`${month}-01`)}
          allowClear={false}
          inputReadOnly
          maxDate={dayjs()}
          format="MMM YYYY"
          onChange={(v) => v && setMonth(v.format('YYYY-MM'))}
        />
      </div>
      {query.isLoading ? (
        <PageSkeleton variant="dashboard" />
      ) : query.error || !s ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <>
          <StatGrid>
            <StatCard label={t('staff.training.sessions')} value={formatNumber(s.totalSessions)} />
            <StatCard label={t('staff.training.sales')} value={formatCurrency(s.totalSales)} />
            <StatCard label={t('staff.training.commissionTotal')} value={formatCurrency(s.totalCommission)} />
          </StatGrid>
          <Section title={t('staff.training.byTrainer')} id="pp-training-by-trainer">
            {!s.trainers?.length ? (
              <p className="pp-muted">{t('staff.training.noTrainers')}</p>
            ) : (
              <ul className="pp-staff-list">
                {s.trainers.map((r) => (
                  <li key={r.trainerId} className="pp-surface pp-staff-card">
                    <div className="pp-staff-card__top">
                      <span className="pp-staff-card__title">{r.trainerName}</span>
                      <span className="pp-stat pp-training-commission">{formatCurrency(r.commission)}</span>
                    </div>
                    <p className="pp-staff-card__meta">
                      {t('staff.training.summaryLine', {
                        sessions: r.sessions,
                        packages: r.packagesSold,
                        sales: formatCurrency(r.salesAmount),
                        percent: formatNumber(r.commissionPercent),
                      })}
                    </p>
                  </li>
                ))}
              </ul>
            )}
          </Section>
        </>
      )}
    </>
  );
};

const trainerSchema = (needBranch: boolean) =>
  z
    .object({
      name: z.string().trim().min(1).max(100),
      phone: z.union([z.literal(''), z.string().regex(/^[6-9]\d{9}$/)]).optional(),
      speciality: z.string().max(100).optional(),
      commissionPercent: z.number().min(0).max(100),
      active: z.boolean(),
      branchId: z.string().nullable().optional(),
    })
    .refine((v) => !needBranch || !!v.branchId, { path: ['branchId'] });
type TrainerForm = z.infer<ReturnType<typeof trainerSchema>>;

/** training/trainers/new and training/trainers/:id. */
export const TrainerSheet = () => {
  const { t } = useTranslation();
  const { id } = useParams();
  const isNew = !id;
  const { isOwner, base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const branches = useOwnerBranches(isOwner && isNew);
  const trainers = useTrainers();
  const existing = trainers.data?.find((tr) => String(tr.id) === id);
  const close = () => navigate(`${base}/training`);
  const schema = useMemo(() => trainerSchema(isOwner && isNew), [isOwner, isNew]);
  const { control, handleSubmit, setError, reset, formState } = useForm<TrainerForm>({
    resolver: zodResolver(schema),
    defaultValues: { name: '', phone: '', speciality: '', commissionPercent: 0, active: true, branchId: null },
  });
  useEffect(() => {
    if (existing)
      reset({ name: existing.name ?? '', phone: existing.phone ?? '', speciality: existing.speciality ?? '', commissionPercent: existing.commissionPercent ?? 0, active: !!existing.active });
  }, [existing, reset]);
  const save = useMutation({
    mutationFn: (v: TrainerForm) => {
      const body = { name: v.name.trim(), phone: v.phone || undefined, speciality: v.speciality?.trim() || undefined, commissionPercent: v.commissionPercent, active: v.active };
      return isNew
        ? http.post<Trainer>('/manage/trainers', { ...body, branchId: v.branchId ? Number(v.branchId) : undefined })
        : http.put<Trainer>(`/manage/trainers/${id}`, body);
    },
    onSuccess: () => {
      void message.success(t('staff.training.saved'), 2.5);
      void client.invalidateQueries({ queryKey: ['staff', 'training'] });
    },
    onError: (error) => applyServerErrors(error, setError),
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);
  const submit = handleSubmit((v) => save.mutate(v));
  return (
    <ResponsiveSheet
      title={isNew ? t('staff.training.addTrainer') : t('staff.training.editTrainer')}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
          {t('staff.training.save')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={submit} noValidate>
        <TextField control={control} name="name" label={t('staff.training.name')} maxLength={100} autoComplete="off" />
        <TextField control={control} name="phone" label={t('staff.training.phone')} required={false} inputMode="tel" maxLength={10} addonBefore="+91" />
        <TextField control={control} name="speciality" label={t('staff.training.speciality')} required={false} maxLength={100} hint={t('staff.training.specialityHint')} />
        {isOwner && isNew && (
          <SelectField
            control={control}
            name="branchId"
            label={t('owner.common.branch')}
            placeholder={t('owner.common.chooseBranch')}
            options={(branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE').map((b) => ({ value: String(b.id), label: b.name ?? '' }))}
          />
        )}
        <NumberField control={control} name="commissionPercent" label={t('staff.training.commissionLabel')} min={0} max={100} decimal hint={t('staff.training.commissionHint')} />
        <CheckboxField control={control} name="active" label={t('staff.training.activeLabel')} />
      </form>
    </ResponsiveSheet>
  );
};

const packageSchema = z.object({
  name: z.string().trim().min(1).max(80),
  sessions: z.number().int().min(1).max(200),
  validityDays: z.number().int().min(1).max(365),
  price: z.number().min(0),
  active: z.boolean(),
});
type PackageForm = z.infer<typeof packageSchema>;

/** training/packages/new and training/packages/:id (Gym Owner). */
export const PtPackageSheet = () => {
  const { t } = useTranslation();
  const { id } = useParams();
  const isNew = !id;
  const { base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const packages = usePtPackages();
  const existing = packages.data?.find((p) => String(p.id) === id);
  const close = () => navigate(`${base}/training?tab=packages`);
  const { control, handleSubmit, setError, reset, formState } = useForm<PackageForm>({
    resolver: zodResolver(packageSchema),
    defaultValues: { name: '', active: true } as PackageForm,
  });
  useEffect(() => {
    if (existing) reset({ name: existing.name ?? '', sessions: existing.sessions, validityDays: existing.validityDays, price: existing.price, active: !!existing.active } as PackageForm);
  }, [existing, reset]);
  const save = useMutation({
    mutationFn: (v: PackageForm) => (isNew ? http.post<PtPackage>('/owner/pt-packages', v) : http.put<PtPackage>(`/owner/pt-packages/${id}`, v)),
    onSuccess: () => {
      void message.success(t('staff.training.saved'), 2.5);
      void client.invalidateQueries({ queryKey: ['staff', 'training'] });
    },
    onError: (error) => applyServerErrors(error, setError),
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);
  const submit = handleSubmit((v) => save.mutate(v));
  return (
    <ResponsiveSheet
      title={isNew ? t('staff.training.addPackage') : t('staff.training.editPackage')}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
          {t('staff.training.save')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={submit} noValidate>
        <TextField control={control} name="name" label={t('staff.training.packageName')} maxLength={80} hint={t('staff.training.packageNameHint')} />
        <NumberField control={control} name="sessions" label={t('staff.training.sessionsLabel')} min={1} max={200} step={1} />
        <NumberField control={control} name="validityDays" label={t('staff.training.validity')} min={1} max={365} step={1} hint={t('staff.training.validityHint')} />
        <NumberField control={control} name="price" label={t('staff.training.price')} min={0} decimal prefix="₹" />
        <CheckboxField control={control} name="active" label={t('staff.training.onSale')} />
      </form>
    </ResponsiveSheet>
  );
};
