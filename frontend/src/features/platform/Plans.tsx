import { useEffect, useState } from 'react';
import { Outlet, useNavigate, useParams } from 'react-router-dom';
import { Button, Segmented, Switch, Table } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import type { TFunction } from 'i18next';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import { StatusTag } from '../../components/StatusTag';
import { EmptyState, ListCard, PageHeader, PageSkeleton } from '../../components/ui/Page';
import { QueryError, useIsCompact } from '../../components/ui/data';
import { ConfirmDangerModal, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, NumberField, SegmentedField, TextAreaField, TextField } from '../../components/form/form';
import {
  BenefitsField,
  benefitsSchema,
  cleanBenefits,
  cleanDescription,
  DESCRIPTION_LENGTH,
  descriptionSchema,
} from '../../components/plans/PlanBenefits';
import { FeaturesField, PLAN_FEATURES } from '../../components/plans/features';
import { Stagger } from '../../components/motion/motion';
import { useUrlState } from '../../hooks/useUrlState';
import { formatCurrency } from '../../utils/format';
import { api, handleActionError, invalidatePlatform, keys, type Plan } from './api';
import { NotFoundBlock, SwitchField, usePlanText } from './shared';
import './platform.css';

const FILTERS = ['true', 'false', 'all'] as const;

const usePlanLines = () => {
  const { t } = useTranslation();
  const { limits } = usePlanText();
  return {
    price: (p: Plan) => `${formatCurrency(p.price)} ${t(`platform.plans.per.${p.billingCycle}`)}`,
    limits,
    buddy: (p: Plan) => (p.aiBuddyEnabled ? t('platform.plans.buddyOn', { count: p.aiDailyLimitPerMember ?? 0 }) : t('platform.plans.buddyOff')),
  };
};

/** Subscription plans with Active / Inactive / All in ?active= (Design.md 8.2). */
const PlansPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const lines = usePlanLines();
  const { values, set } = useUrlState(['active'] as const);
  const filter = (FILTERS as readonly string[]).includes(values.active) ? values.active : 'true';
  // One request for every plan; the Active / Inactive views filter it (plans are a short list)
  const plans = useQuery({ queryKey: [...keys.plans, 'all'], queryFn: () => api.plans() });
  const rows = (plans.data?.items ?? []).filter((p) => filter === 'all' || String(p.active) === filter);

  const body = plans.isLoading ? (
    <PageSkeleton variant="list" />
  ) : plans.error ? (
    <QueryError error={plans.error} onRetry={() => void plans.refetch()} />
  ) : !rows.length ? (
    <EmptyState title={t('platform.plans.empty')} />
  ) : compact ? (
    <Stagger className="pp-card-list__items">
      {rows.map((p) => (
        <ListCard
          key={p.id}
          to={`/platform/plans/${p.id}`}
          title={<span title={p.name}>{p.name}</span>}
          status={<StatusTag status={p.active ? 'ACTIVE' : 'INACTIVE'} />}
          meta={`${t(`platform.plans.cycle.${p.billingCycle}`)} · ${lines.price(p)}`}
          keyValue={[lines.limits(p), lines.buddy(p), p.benefits?.length ? t('plans.benefitsCount', { count: p.benefits.length }) : null]
            .filter(Boolean)
            .join(' · ')}
        />
      ))}
    </Stagger>
  ) : (
    <Table<Plan>
      className="pp-data-table"
      rowKey="id"
      dataSource={rows}
      pagination={false}
      onRow={(p) => ({ onClick: () => navigate(`/platform/plans/${p.id}`), className: 'pp-row-link' })}
      columns={[
        { title: t('platform.plans.name'), dataIndex: 'name' },
        { title: t('platform.plans.cycleLabel'), dataIndex: 'billingCycle', render: (v: string) => t(`platform.plans.cycle.${v}`) },
        { title: t('platform.plans.price'), dataIndex: 'price', align: 'right', render: (v: number) => <span className="pp-tabular">{formatCurrency(v)}</span> },
        { title: t('platform.plans.limits'), key: 'limits', render: (_, p) => lines.limits(p) },
        { title: t('platform.plans.buddy'), key: 'buddy', render: (_, p) => lines.buddy(p) },
        { title: t('plans.benefits'), key: 'benefits', render: (_, p) => (p.benefits?.length ? t('plans.benefitsCount', { count: p.benefits.length }) : '-') },
        { title: t('platform.gyms.col.status'), dataIndex: 'active', render: (v: boolean) => <StatusTag status={v ? 'ACTIVE' : 'INACTIVE'} /> },
      ]}
    />
  );

  return (
    <div className="pp-page">
      <PageHeader
        title={t('platform.plans.title')}
        actions={
          !compact && (
            <Button type="primary" onClick={() => navigate('/platform/plans/new')}>
              {t('platform.plans.add')}
            </Button>
          )
        }
      />
      <div className="pp-scroll-x">
        <Segmented
          value={filter}
          onChange={(v) => set({ active: v === 'true' ? null : String(v) })}
          options={FILTERS.map((f) => ({ value: f, label: t(`platform.plans.filter.${f}`) }))}
          aria-label={t('platform.plans.filterLabel')}
        />
      </div>
      {body}
      {compact && (
        <StickyActionBar>
          <Button type="primary" size="large" onClick={() => navigate('/platform/plans/new')}>
            {t('platform.plans.add')}
          </Button>
        </StickyActionBar>
      )}
      <Outlet />
    </div>
  );
};

const schema = (t: TFunction) => {
  const required = { required_error: t('form.required'), invalid_type_error: t('form.required') };
  const range = (min: number, max: number) => t('platform.common.range', { min, max });
  return z
    .object({
      name: z.string(required).trim().min(1, t('form.required')).max(80, t('platform.common.maxChars', { count: 80 })),
      billingCycle: z.enum(['MONTHLY', 'YEARLY']),
      price: z.number(required).min(0, t('platform.renew.amountRule')).max(99999999.99, t('platform.renew.amountRule')),
      maxBranches: z.number(required).int().min(1, range(1, 1000)).max(1000, range(1, 1000)),
      maxMembers: z.number().int().min(1, range(1, 1000000)).max(1000000, range(1, 1000000)).nullable().optional(),
      aiBuddyEnabled: z.boolean(),
      aiDailyLimitPerMember: z.number().int().min(0, range(0, 1000)).max(1000, range(0, 1000)).nullable().optional(),
      description: descriptionSchema(t),
      benefits: benefitsSchema(t),
      features: z.array(z.enum(PLAN_FEATURES)),
    });
};
type Values = z.infer<ReturnType<typeof schema>>;

/** Create (/plans/new) or edit (/plans/:id) in a route-backed ResponsiveSheet. */
export const PlanSheet = () => {
  const { t } = useTranslation();
  const { id } = useParams();
  const navigate = useNavigate();
  const client = useQueryClient();
  const isNew = !id;
  const plans = useQuery({ queryKey: [...keys.plans, 'all'], queryFn: () => api.plans(), enabled: !isNew });
  const plan = plans.data?.items.find((p) => String(p.id) === id);
  const [confirmOff, setConfirmOff] = useState(false);
  const close = () => navigate('/platform/plans');

  const form = useForm<Values>({
    resolver: zodResolver(schema(t)),
    defaultValues: { name: '', billingCycle: 'MONTHLY', aiBuddyEnabled: false, aiDailyLimitPerMember: 0, maxMembers: null, description: '', benefits: [], features: [...PLAN_FEATURES] },
  });
  useEffect(() => {
    if (plan) form.reset({ ...plan, maxMembers: plan.maxMembers ?? null, description: plan.description ?? '', benefits: plan.benefits ?? [], features: (plan.features ?? []) as Values['features'] } as Values);
  }, [plan]);
  const buddy = form.watch('aiBuddyEnabled');

  const save = useMutation({
    mutationFn: (v: Values) => {
      const body = {
        ...v,
        maxMembers: v.maxMembers ?? null,
        aiDailyLimitPerMember: v.aiBuddyEnabled ? v.aiDailyLimitPerMember ?? 0 : 0,
        description: cleanDescription(v.description),
        benefits: cleanBenefits(v.benefits),
      };
      return isNew ? http.post<Plan>('/platform/subscription-plans', body) : http.put<Plan>(`/platform/subscription-plans/${id}`, body);
    },
    onSuccess: () => {
      toast.success(isNew ? t('platform.plans.created') : t('platform.plans.updated'));
      invalidatePlatform(client);
    },
    onError: (error) => {
      const apiError = toApiError(error);
      if (apiError.fieldErrors.length) applyServerErrors(error, form.setError);
      else handleActionError(error, client, t('platform.plans.notFound'));
    },
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);

  const status = useMutation({
    mutationFn: (active: boolean) => http.patch<Plan>(`/platform/subscription-plans/${id}/status`, { active }),
    onSuccess: (data) => {
      toast.success(data.active ? t('platform.plans.activated') : t('platform.plans.deactivated'));
      invalidatePlatform(client);
      setConfirmOff(false);
    },
    onError: (error) => {
      handleActionError(error, client, t('platform.plans.notFound'));
      setConfirmOff(false);
    },
  });

  const submit = form.handleSubmit((v) => save.mutate(v));
  const loadingPlan = !isNew && plans.isLoading;
  const missing = !isNew && !plans.isLoading && !plan;

  return (
    <ResponsiveSheet
      title={isNew ? t('platform.plans.newTitle') : t('platform.plans.editTitle')}
      onClose={close}
      dirty={form.formState.isDirty && !save.isSuccess}
      footer={
        !missing &&
        !loadingPlan && (
          <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
            {isNew ? t('platform.plans.create') : t('platform.plans.save')}
          </Button>
        )
      }
    >
      {loadingPlan ? (
        <PageSkeleton variant="form" />
      ) : missing ? (
        plans.error ? <QueryError error={plans.error} onRetry={() => void plans.refetch()} /> : <NotFoundBlock message={t('platform.plans.notFound')} to="/platform/plans" label={t('platform.plans.back')} />
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <TextField control={form.control} name="name" label={t('platform.plans.name')} maxLength={80} />
          <TextAreaField
            control={form.control}
            name="description"
            label={t('plans.description')}
            hint={t('plans.descriptionHint')}
            required={false}
            maxLength={DESCRIPTION_LENGTH}
          />
          <SegmentedField
            control={form.control}
            name="billingCycle"
            label={t('platform.plans.cycleLabel')}
            options={[
              { value: 'MONTHLY', label: t('platform.plans.cycle.MONTHLY') },
              { value: 'YEARLY', label: t('platform.plans.cycle.YEARLY') },
            ]}
          />
          <NumberField control={form.control} name="price" label={t('platform.plans.price')} min={0} decimal prefix="₹" />
          <NumberField control={form.control} name="maxBranches" label={t('platform.plans.maxBranches')} min={1} max={1000} />
          <NumberField
            control={form.control}
            name="maxMembers"
            label={t('platform.plans.maxMembers')}
            hint={t('platform.plans.maxMembersHint')}
            required={false}
            min={1}
            max={1000000}
          />
          <SwitchField control={form.control} name="aiBuddyEnabled" label={t('platform.plans.buddyIncluded')} />
          <NumberField
            control={form.control}
            name="aiDailyLimitPerMember"
            label={t('platform.plans.dailyMessages')}
            hint={buddy ? undefined : t('platform.plans.dailyMessagesOff')}
            disabled={!buddy}
            min={0}
            max={1000}
          />
          <FeaturesField control={form.control} name="features" />
          <BenefitsField control={form.control} name="benefits" kind="subscription" />
          {plan && (
            <div className="pp-switch-row">
              <div className="pp-danger__text">
                <span className="pp-field__label" id="pp-plan-status">
                  {t('platform.plans.activeLabel')}
                </span>
                <span className="pp-field__hint">{t('platform.plans.activeHint')}</span>
              </div>
              <Switch
                checked={!!plan.active}
                loading={status.isPending}
                aria-labelledby="pp-plan-status"
                onChange={(on) => (on ? status.mutate(true) : setConfirmOff(true))}
              />
            </div>
          )}
          <button type="submit" hidden />
        </form>
      )}
      <ConfirmDangerModal
        open={confirmOff}
        title={t('platform.plans.deactivateTitle', { name: plan?.name })}
        consequences={[t('platform.plans.deactivateHint')]}
        confirmText={t('platform.plans.deactivate')}
        loading={status.isPending}
        onConfirm={() => status.mutate(false)}
        onCancel={() => setConfirmOff(false)}
      />
    </ResponsiveSheet>
  );
};

export default PlansPage;
