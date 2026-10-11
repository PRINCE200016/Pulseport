import { useEffect } from 'react';
import { Outlet, useNavigate, useParams } from 'react-router-dom';
import { Button, Table } from 'antd';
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
import { ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, NumberField, TextField } from '../../components/form/form';
import { Stagger } from '../../components/motion/motion';
import { formatNumber } from '../../utils/format';
import { api, handleActionError, invalidatePlatform, keys, type WorkoutType } from './api';
import { NotFoundBlock, SwitchField } from './shared';
import './platform.css';

const met = (v?: number) => formatNumber(v, { minimumFractionDigits: 1, maximumFractionDigits: 1 });

/** Workout types and MET values, sorted by name by the API (Design.md 8.2). */
const WorkoutTypesPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const types = useQuery({ queryKey: keys.workoutTypes, queryFn: api.workoutTypes });
  const rows = types.data ?? [];
  const open = (w: WorkoutType) => navigate(`/platform/workout-types/${w.id}`);
  const add = () => navigate('/platform/workout-types/new');

  const body = types.isLoading ? (
    <PageSkeleton variant="list" />
  ) : types.error ? (
    <QueryError error={types.error} onRetry={() => void types.refetch()} />
  ) : !rows.length ? (
    <EmptyState title={t('platform.workouts.empty')} action={<Button onClick={add}>{t('platform.workouts.add')}</Button>} />
  ) : compact ? (
    <Stagger className="pp-card-list__items">
      {rows.map((w) => (
        <ListCard
          key={w.id}
          to={`/platform/workout-types/${w.id}`}
          title={<span title={w.name}>{w.name}</span>}
          status={<StatusTag status={w.active ? 'ACTIVE' : 'INACTIVE'} />}
          keyValue={t('platform.workouts.met', { value: met(w.metValue) })}
        />
      ))}
    </Stagger>
  ) : (
    <Table<WorkoutType>
      className="pp-data-table"
      rowKey="id"
      dataSource={rows}
      pagination={false}
      onRow={(w) => ({ onClick: () => open(w), className: 'pp-row-link' })}
      columns={[
        { title: t('platform.workouts.name'), dataIndex: 'name' },
        { title: t('platform.workouts.metLabel'), dataIndex: 'metValue', align: 'right', render: (v: number) => <span className="pp-tabular">{met(v)}</span> },
        { title: t('platform.gyms.col.status'), dataIndex: 'active', render: (v: boolean) => <StatusTag status={v ? 'ACTIVE' : 'INACTIVE'} /> },
        {
          title: <span className="pp-visually-hidden">{t('platform.common.actions')}</span>,
          key: 'edit',
          render: (_, w) => (
            <Button
              type="link"
              aria-label={t('platform.workouts.editNamed', { name: w.name })}
              onClick={(e) => {
                e.stopPropagation();
                open(w);
              }}
            >
              {t('common.edit')}
            </Button>
          ),
        },
      ]}
    />
  );

  return (
    <div className="pp-page">
      <PageHeader title={t('platform.workouts.title')} actions={!compact && <Button type="primary" onClick={add}>{t('platform.workouts.add')}</Button>} />
      {body}
      {compact && (
        <StickyActionBar>
          <Button type="primary" size="large" onClick={add}>
            {t('platform.workouts.add')}
          </Button>
        </StickyActionBar>
      )}
      <Outlet />
    </div>
  );
};

const schema = (t: TFunction) => {
  const required = { required_error: t('form.required'), invalid_type_error: t('form.required') };
  return z.object({
    name: z.string(required).trim().min(1, t('form.required')).max(60, t('platform.common.maxChars', { count: 60 })),
    metValue: z
      .number(required)
      .min(0.1, t('platform.workouts.metRule'))
      .max(25, t('platform.workouts.metRule'))
      .refine((v) => Math.abs(v * 10 - Math.round(v * 10)) < 1e-9, t('platform.workouts.metRule')),
    active: z.boolean(),
  });
};
type Values = z.infer<ReturnType<typeof schema>>;

export const WorkoutTypeSheet = () => {
  const { t } = useTranslation();
  const { id } = useParams();
  const navigate = useNavigate();
  const client = useQueryClient();
  const isNew = !id;
  const types = useQuery({ queryKey: keys.workoutTypes, queryFn: api.workoutTypes, enabled: !isNew });
  const type = types.data?.find((w) => String(w.id) === id);
  const close = () => navigate('/platform/workout-types');
  const form = useForm<Values>({ resolver: zodResolver(schema(t)), defaultValues: { name: '', active: true } });
  useEffect(() => {
    if (type) form.reset({ name: type.name ?? '', metValue: type.metValue, active: !!type.active });
  }, [type]);

  const save = useMutation({
    mutationFn: (v: Values) => (isNew ? http.post<WorkoutType>('/platform/workout-types', v) : http.put<WorkoutType>(`/platform/workout-types/${id}`, v)),
    onSuccess: () => {
      toast.success(isNew ? t('platform.workouts.created') : t('platform.workouts.updated'));
      invalidatePlatform(client);
    },
    onError: (error) => {
      if (toApiError(error).fieldErrors.length) applyServerErrors(error, form.setError);
      else handleActionError(error, client, t('platform.workouts.notFound'));
    },
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);

  const submit = form.handleSubmit((v) => save.mutate(v));
  const loading = !isNew && types.isLoading;
  const missing = !isNew && !types.isLoading && !type;

  return (
    <ResponsiveSheet
      title={isNew ? t('platform.workouts.newTitle') : t('platform.workouts.editTitle')}
      onClose={close}
      dirty={form.formState.isDirty && !save.isSuccess}
      footer={
        !loading &&
        !missing && (
          <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
            {isNew ? t('platform.workouts.add') : t('platform.workouts.save')}
          </Button>
        )
      }
    >
      {loading ? (
        <PageSkeleton variant="form" />
      ) : missing ? (
        types.error ? (
          <QueryError error={types.error} onRetry={() => void types.refetch()} />
        ) : (
          <NotFoundBlock message={t('platform.workouts.notFound')} to="/platform/workout-types" label={t('platform.workouts.back')} />
        )
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <TextField control={form.control} name="name" label={t('platform.workouts.name')} maxLength={60} />
          <NumberField
            control={form.control}
            name="metValue"
            label={t('platform.workouts.metLabel')}
            hint={t('platform.workouts.metHint')}
            min={0.1}
            max={25}
            step={0.1}
            decimal
          />
          <SwitchField control={form.control} name="active" label={t('platform.workouts.activeLabel')} />
          <button type="submit" hidden />
        </form>
      )}
    </ResponsiveSheet>
  );
};

export default WorkoutTypesPage;
