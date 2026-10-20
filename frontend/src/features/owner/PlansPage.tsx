import { useEffect, useMemo } from 'react';
import { Outlet, useNavigate, useParams } from 'react-router-dom';
import { App, Button, Radio, Select, Switch } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { PageHeader, ListCard, PageSkeleton } from '../../components/ui/Page';
import { DataTable, QueryError, usePagedQuery, useIsCompact } from '../../components/ui/data';
import { FilterBar, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, FieldShell, NumberField, SelectField, TextAreaField, TextField } from '../../components/form/form';
import {
  BenefitsField,
  benefitsSchema,
  cleanBenefits,
  cleanDescription,
  DESCRIPTION_LENGTH,
  descriptionSchema,
} from '../../components/plans/PlanBenefits';
import { StatusTag } from '../../components/StatusTag';
import { useUrlState } from '../../hooks/useUrlState';
import { formatCurrency, formatNumber } from '../../utils/format';
import { ownerApi, ownerKeys, type MembershipPlan } from './api';
import { Kv, useOwnerErrors, useRules, useSheetClose } from './shared';
import './owner.css';

const LIST = '/owner/plans';

const accessLabel = (plan: MembershipPlan, t: TFunction) =>
  plan.accessType === 'ALL_BRANCHES' ? t('owner.plans.allBranches') : t('owner.plans.branchOnly', { name: plan.branchName });
const durationLabel = (days: number | undefined, t: TFunction) => t('owner.plans.days', { count: days ?? 0, value: formatNumber(days) });
const planStatus = (plan: MembershipPlan) => (plan.active ? 'ACTIVE' : 'INACTIVE');

export const PlansList = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['branchId', 'accessType', 'active'] as const);
  const branches = useQuery({ queryKey: [...ownerKeys.branches, 'all'], queryFn: ownerApi.allBranches });
  const branchOptions = (branches.data?.items ?? []).map((b) => ({ value: String(b.id), label: b.name ?? '' }));
  const query = usePagedQuery<MembershipPlan>({
    queryKey: [...ownerKeys.plans, 'list', values.branchId, values.accessType, values.active],
    fetchPage: (p) => ownerApi.plans({ ...values, page: p, size: 20, sort: 'name,asc' }),
    page,
    accumulate: compact,
  });
  const filtered = !!(values.branchId || values.accessType || values.active);
  const addButton = (
    <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate('new')}>
      {t('owner.plans.add')}
    </Button>
  );
  const select = (label: string, options: { value: string; label: string }[]) => (value: string, onChange: (v: string) => void) => (
    <Select value={value} onChange={onChange} aria-label={label} options={[{ value: '', label: t('filters.all') }, ...options]} />
  );
  const accessOptions = [
    { value: 'SINGLE_BRANCH', label: t('owner.plans.singleBranch') },
    { value: 'ALL_BRANCHES', label: t('owner.plans.allBranches') },
  ];
  const activeOptions = [
    { value: 'true', label: t('statusNames.ACTIVE') },
    { value: 'false', label: t('statusNames.INACTIVE') },
  ];

  return (
    <div className="pp-page">
      <PageHeader title={t('nav.membershipPlans')} actions={compact ? undefined : addButton} />
      <FilterBar
        values={values}
        onApply={set}
        filters={[
          {
            key: 'branchId',
            label: t('owner.plans.validAt'),
            render: select(t('owner.plans.validAt'), branchOptions),
            chip: (v) => branchOptions.find((o) => o.value === v)?.label ?? v,
          },
          {
            key: 'accessType',
            label: t('owner.plans.access'),
            render: select(t('owner.plans.access'), accessOptions),
            chip: (v) => accessOptions.find((o) => o.value === v)?.label ?? v,
          },
          {
            key: 'active',
            label: t('owner.common.status'),
            render: select(t('owner.common.status'), activeOptions),
            chip: (v) => activeOptions.find((o) => o.value === v)?.label ?? v,
          },
        ]}
      />
      <DataTable<MembershipPlan>
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        caption={t('nav.membershipPlans')}
        onRowClick={(row) => navigate(String(row.id))}
        empty={
          filtered
            ? { title: t('owner.plans.emptyFiltered') }
            : { title: t('owner.plans.empty'), description: t('owner.plans.emptyHint'), action: compact ? undefined : addButton }
        }
        columns={[
          { title: t('owner.plans.name'), dataIndex: 'name' },
          { title: t('owner.plans.access'), key: 'access', render: (_: unknown, row) => accessLabel(row, t) },
          { title: t('owner.plans.duration'), dataIndex: 'durationDays', align: 'right', render: (d: number) => durationLabel(d, t) },
          { title: t('owner.plans.price'), dataIndex: 'price', align: 'right', render: (p: number) => formatCurrency(p) },
          { title: t('plans.benefits'), key: 'benefits', render: (_: unknown, row) => (row.benefits?.length ? t('plans.benefitsCount', { count: row.benefits.length }) : '-') },
          { title: t('owner.common.status'), key: 'status', render: (_: unknown, row) => <StatusTag status={planStatus(row)} /> },
        ]}
        mobileRender={(row) => (
          <ListCard
            to={String(row.id)}
            title={row.name}
            status={<StatusTag status={planStatus(row)} />}
            meta={accessLabel(row, t)}
            keyValue={[durationLabel(row.durationDays, t), formatCurrency(row.price), row.benefits?.length ? t('plans.benefitsCount', { count: row.benefits.length }) : null]
              .filter(Boolean)
              .join(' · ')}
          />
        )}
      />
      {compact && <StickyActionBar>{addButton}</StickyActionBar>}
      <Outlet />
    </div>
  );
};

/** Price: at least 0, at most 8 digits and 2 decimals (backend rule). */
const PRICE = /^\d{1,8}(\.\d{1,2})?$/;

const usePlanRules = () => {
  const r = useRules();
  const { t } = r;
  return useMemo(
    () => ({
      name: r.required(80),
      durationDays: z
        .number({ required_error: t('form.required'), invalid_type_error: t('form.required') })
        .int(t('owner.plans.durationRange'))
        .min(1, t('owner.plans.durationRange'))
        .max(3660, t('owner.plans.durationRange')),
      price: z
        .number({ required_error: t('form.required'), invalid_type_error: t('form.required') })
        .min(0, t('owner.plans.priceRule'))
        .refine((v) => PRICE.test(String(v)), t('owner.plans.priceRule')),
      description: descriptionSchema(t),
      benefits: benefitsSchema(t),
    }),
    [t],
  );
};

type CreateValues = {
  name: string;
  accessType: 'SINGLE_BRANCH' | 'ALL_BRANCHES';
  branchId?: number | null;
  durationDays?: number;
  price?: number;
  description?: string;
  benefits: string[];
};

export const PlanCreateSheet = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const queryClient = useQueryClient();
  const sheet = useSheetClose(LIST);
  const branches = useQuery({ queryKey: ownerKeys.activeBranches, queryFn: ownerApi.activeBranches });
  const rules = usePlanRules();
  const schema = useMemo(
    () =>
      z
        .object({
          name: rules.name,
          accessType: z.enum(['SINGLE_BRANCH', 'ALL_BRANCHES']),
          branchId: z.number().nullish(),
          durationDays: rules.durationDays,
          price: rules.price,
          description: rules.description,
          benefits: rules.benefits,
        })
        .refine((v) => v.accessType === 'ALL_BRANCHES' || v.branchId != null, { path: ['branchId'], message: t('owner.plans.branchRequired') }),
    [rules, t],
  );
  const form = useForm<CreateValues>({ resolver: zodResolver(schema), defaultValues: { name: '', accessType: 'SINGLE_BRANCH', branchId: null, description: '', benefits: [] } });
  const accessType = useWatch({ control: form.control, name: 'accessType' });
  const create = useMutation({
    mutationFn: (v: CreateValues) =>
      ownerApi.createPlan({
        name: v.name.trim(),
        accessType: v.accessType,
        branchId: v.accessType === 'SINGLE_BRANCH' ? (v.branchId ?? undefined) : undefined,
        durationDays: v.durationDays!,
        price: v.price!,
        description: cleanDescription(v.description) ?? undefined,
        benefits: cleanBenefits(v.benefits),
      }),
    onSuccess: (plan) => {
      void queryClient.invalidateQueries({ queryKey: ownerKeys.plans });
      void message.success(t('owner.plans.created', { name: plan.name }));
      sheet.closeAfterSave();
    },
    onError: (error) => applyServerErrors(error, form.setError),
  });
  const submit = form.handleSubmit((v) => create.mutate(v));
  return (
    <ResponsiveSheet
      title={t('owner.plans.add')}
      onClose={sheet.close}
      dirty={form.formState.isDirty && !sheet.saved}
      footer={
        <>
          <Button size="large" onClick={sheet.close}>
            {t('common.cancel')}
          </Button>
          <Button type="primary" size="large" loading={create.isPending} onClick={submit}>
            {t('owner.plans.add')}
          </Button>
        </>
      }
    >
      <form onSubmit={submit} noValidate className="pp-form-stack">
        <TextField control={form.control} name="name" label={t('owner.plans.name')} maxLength={80} autoComplete="off" />
        <Controller
          control={form.control}
          name="accessType"
          render={({ field }) => (
            <FieldShell label={t('owner.plans.access')} hint={t('owner.plans.accessFixed')}>
              {({ describedBy }) => (
                <Radio.Group value={field.value} onChange={(e) => field.onChange(e.target.value)} aria-describedby={describedBy} className="pp-radio-stack">
                  <Radio value="SINGLE_BRANCH">{t('owner.plans.thisBranchOnly')}</Radio>
                  <Radio value="ALL_BRANCHES">{t('owner.plans.allBranches')}</Radio>
                </Radio.Group>
              )}
            </FieldShell>
          )}
        />
        {accessType === 'SINGLE_BRANCH' && (
          <SelectField
            control={form.control}
            name="branchId"
            label={t('owner.common.branch')}
            placeholder={t('owner.common.chooseBranch')}
            loading={branches.isLoading}
            showSearch
            options={(branches.data?.items ?? []).map((b) => ({ value: b.id!, label: b.name ?? '' }))}
          />
        )}
        <NumberField control={form.control} name="durationDays" label={t('owner.plans.durationDays')} min={1} max={3660} step={1} hint={t('owner.plans.durationRange')} />
        <NumberField control={form.control} name="price" label={t('owner.plans.price')} min={0} step={0.01} decimal prefix="₹" hint={t('owner.plans.priceHint')} />
        <TextAreaField
          control={form.control}
          name="description"
          label={t('plans.description')}
          hint={t('plans.descriptionHint')}
          required={false}
          maxLength={DESCRIPTION_LENGTH}
        />
        <BenefitsField control={form.control} name="benefits" kind="membership" />
        <button type="submit" hidden />
      </form>
    </ResponsiveSheet>
  );
};

type EditValues = { name: string; durationDays?: number; price?: number; description?: string; benefits: string[] };

export const PlanEditSheet = () => {
  const { id = '' } = useParams();
  const { t } = useTranslation();
  const { message } = App.useApp();
  const queryClient = useQueryClient();
  const sheet = useSheetClose(LIST);
  const query = useQuery({ queryKey: [...ownerKeys.plans, 'detail', id], queryFn: () => ownerApi.plan(id) });
  const { handle } = useOwnerErrors(() => void query.refetch());
  const rules = usePlanRules();
  const schema = useMemo(
    () => z.object({ name: rules.name, durationDays: rules.durationDays, price: rules.price, description: rules.description, benefits: rules.benefits }),
    [rules],
  );
  const form = useForm<EditValues>({ resolver: zodResolver(schema), defaultValues: { name: '', description: '', benefits: [] } });
  const { reset } = form;
  useEffect(() => {
    if (query.data)
      reset({
        name: query.data.name ?? '',
        durationDays: query.data.durationDays,
        price: query.data.price,
        description: query.data.description ?? '',
        benefits: query.data.benefits ?? [],
      });
  }, [query.data, reset]);

  const onSaved = (plan: MembershipPlan) => {
    queryClient.setQueryData([...ownerKeys.plans, 'detail', id], plan);
    void queryClient.invalidateQueries({ queryKey: [...ownerKeys.plans, 'list'] });
  };
  const save = useMutation({
    mutationFn: (v: EditValues) =>
      ownerApi.updatePlan(id, {
        name: v.name.trim(),
        durationDays: v.durationDays!,
        price: v.price!,
        description: cleanDescription(v.description) ?? undefined,
        benefits: cleanBenefits(v.benefits),
      }),
    onSuccess: (plan) => {
      onSaved(plan);
      void message.success(t('owner.plans.saved'));
      sheet.closeAfterSave();
    },
    onError: (error) => applyServerErrors(error, form.setError),
  });
  const status = useMutation({
    mutationFn: (active: boolean) => ownerApi.planStatus(id, { active }),
    onSuccess: (plan) => {
      onSaved(plan);
      void message.success(t(plan.active ? 'owner.plans.activated' : 'owner.plans.deactivated'));
    },
    onError: handle,
  });
  const submit = form.handleSubmit((v) => save.mutate(v));
  const plan = query.data;

  return (
    <ResponsiveSheet
      title={plan?.name ?? t('owner.plans.editTitle')}
      onClose={sheet.close}
      dirty={form.formState.isDirty && !sheet.saved}
      footer={
        <>
          <Button size="large" onClick={sheet.close}>
            {t('common.cancel')}
          </Button>
          <Button type="primary" size="large" loading={save.isPending} disabled={!plan} onClick={submit}>
            {t('owner.plans.save')}
          </Button>
        </>
      }
    >
      {query.isLoading ? (
        <PageSkeleton variant="form" />
      ) : query.error || !plan ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <div className="pp-form-stack">
          <label className="pp-switch-row">
            <span className="pp-switch-row__text">
              <span>{t('owner.plans.activeLabel')}</span>
              <span className="pp-field__hint">{t('owner.plans.statusHint')}</span>
            </span>
            <Switch checked={!!plan.active} loading={status.isPending} onChange={(v) => status.mutate(v)} />
          </label>
          <div className="pp-readonly-group">
            <Kv items={[[t('owner.plans.access'), accessLabel(plan, t)]]} />
            <p className="pp-field__hint">{t('owner.plans.accessFixed')}</p>
          </div>
          <form onSubmit={submit} noValidate className="pp-form-stack">
            <TextField control={form.control} name="name" label={t('owner.plans.name')} maxLength={80} autoComplete="off" />
            <NumberField control={form.control} name="durationDays" label={t('owner.plans.durationDays')} min={1} max={3660} step={1} hint={t('owner.plans.durationRange')} />
            <NumberField control={form.control} name="price" label={t('owner.plans.price')} min={0} step={0.01} decimal prefix="₹" hint={t('owner.plans.priceHint')} />
            <TextAreaField
              control={form.control}
              name="description"
              label={t('plans.description')}
              hint={t('plans.descriptionHint')}
              required={false}
              maxLength={DESCRIPTION_LENGTH}
            />
            <BenefitsField control={form.control} name="benefits" kind="membership" />
            <p className="pp-field__hint">{t('owner.plans.editNote')}</p>
            <button type="submit" hidden />
          </form>
        </div>
      )}
    </ResponsiveSheet>
  );
};

