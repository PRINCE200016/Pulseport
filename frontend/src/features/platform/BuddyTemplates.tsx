import { useEffect } from 'react';
import { Outlet, useNavigate, useParams } from 'react-router-dom';
import { App, Button, Select, Table } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useForm, useWatch } from 'react-hook-form';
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
import { FilterBar, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, SelectField, TextAreaField } from '../../components/form/form';
import { Stagger } from '../../components/motion/motion';
import { useUrlState } from '../../hooks/useUrlState';
import { api, handleActionError, invalidatePlatform, keys, type BuddyTemplate } from './api';
import { NotFoundBlock, SwitchField } from './shared';
import './platform.css';

export const CATEGORIES = ['LOG_REACTION', 'MORNING', 'COMEBACK', 'STREAK', 'GOAL_HIT', 'LIMIT_REACHED', 'AI_UNAVAILABLE', 'WEEKLY_RECAP'] as const;
export const LANGUAGES = ['HINGLISH', 'HINDI', 'ENGLISH'] as const;
type Category = (typeof CATEGORIES)[number];

/** Condition keys per category, as the backend accepts them (BuddyTemplateCategory). */
export const CONDITIONS: Record<Category, string[]> = {
  LOG_REACTION: ['ANY', 'STEPS_GTE_10000', 'SLEEP_LT_360', 'WORKOUT_LOGGED'],
  MORNING: ['ANY', 'YESTERDAY_STEPS_GOAL_MET', 'YESTERDAY_SLEEP_LT_360', 'YESTERDAY_NOT_LOGGED'],
  COMEBACK: ['ANY'],
  STREAK: ['ANY', 'STREAK_GTE_7'],
  GOAL_HIT: ['ANY', 'STEPS_GOAL', 'SLEEP_GOAL', 'WATER_GOAL'],
  LIMIT_REACHED: ['ANY'],
  AI_UNAVAILABLE: ['ANY'],
  WEEKLY_RECAP: ['ANY', 'NO_LOGS'],
};
const PLACEHOLDERS = '{buddy} {name} {steps} {sleep} {water} {streak} {days} {workouts} {minutes}';

const useLabels = () => {
  const { t } = useTranslation();
  return {
    category: (c?: string) => t(`platform.buddy.categories.${c}`, { defaultValue: c ?? '-' }),
    language: (l?: string) => t(`platform.buddy.languages.${l}`, { defaultValue: l ?? '-' }),
    condition: (c?: string) => t(`platform.buddy.conditions.${c}`, { defaultValue: c ?? '-' }),
  };
};

/** Pulse Buddy template messages (spec 9.5, M5.2): list with category and language filters. */
const BuddyTemplatesPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const label = useLabels();
  const { values, set } = useUrlState(['category', 'language'] as const);
  const query = useQuery({ queryKey: [...keys.buddyTemplates, values], queryFn: () => api.buddyTemplates(values) });
  const rows = query.data ?? [];
  const open = (row: BuddyTemplate) => navigate(`/platform/buddy-templates/${row.id}`);
  const add = () => navigate('/platform/buddy-templates/new');

  const body = query.isLoading ? (
    <PageSkeleton variant="list" />
  ) : query.error ? (
    <QueryError error={query.error} onRetry={() => void query.refetch()} />
  ) : !rows.length ? (
    <EmptyState title={t('platform.buddy.empty')} action={<Button onClick={add}>{t('platform.buddy.add')}</Button>} />
  ) : compact ? (
    <Stagger className="pp-card-list__items">
      {rows.map((row) => (
        <ListCard
          key={row.id}
          to={`/platform/buddy-templates/${row.id}`}
          title={<span className="pp-template-text">{row.messageText}</span>}
          status={<StatusTag status={row.active ? 'ACTIVE' : 'INACTIVE'} />}
          meta={`${label.category(row.category)} · ${label.language(row.language)}`}
          keyValue={label.condition(row.conditionKey)}
        />
      ))}
    </Stagger>
  ) : (
    <Table<BuddyTemplate>
      className="pp-data-table"
      rowKey="id"
      dataSource={rows}
      pagination={false}
      onRow={(row) => ({ onClick: () => open(row), className: 'pp-row-link' })}
      columns={[
        { title: t('platform.buddy.message'), dataIndex: 'messageText', render: (v: string) => <span className="pp-template-text">{v}</span> },
        { title: t('platform.buddy.category'), dataIndex: 'category', render: label.category },
        { title: t('platform.buddy.language'), dataIndex: 'language', render: label.language },
        { title: t('platform.buddy.condition'), dataIndex: 'conditionKey', render: label.condition },
        { title: t('platform.gyms.col.status'), dataIndex: 'active', render: (v: boolean) => <StatusTag status={v ? 'ACTIVE' : 'INACTIVE'} /> },
      ]}
    />
  );

  const select = (key: 'category' | 'language', options: readonly string[], render: (v: string) => string, placeholder: string) =>
    (v: string, onChange: (value: string) => void) => (
      <Select
        className="pp-filter-select"
        allowClear
        value={v || undefined}
        onChange={(next) => onChange(next ?? '')}
        placeholder={placeholder}
        aria-label={t(`platform.buddy.${key}`)}
        options={options.map((o) => ({ value: o, label: render(o) }))}
      />
    );

  return (
    <div className="pp-page">
      <PageHeader title={t('platform.buddy.title')} subtitle={t('platform.buddy.subtitle')}
        actions={!compact && <Button type="primary" onClick={add}>{t('platform.buddy.add')}</Button>} />
      <FilterBar
        values={values}
        onApply={set}
        filters={[
          { key: 'category', label: t('platform.buddy.category'), chip: label.category, render: select('category', CATEGORIES, label.category, t('platform.buddy.anyCategory')) },
          { key: 'language', label: t('platform.buddy.language'), chip: label.language, render: select('language', LANGUAGES, label.language, t('platform.buddy.anyLanguage')) },
        ]}
      />
      {body}
      {compact && (
        <StickyActionBar>
          <Button type="primary" size="large" onClick={add}>
            {t('platform.buddy.add')}
          </Button>
        </StickyActionBar>
      )}
      <Outlet />
    </div>
  );
};

const schema = (t: TFunction) =>
  z.object({
    category: z.enum(CATEGORIES, { required_error: t('form.required'), invalid_type_error: t('form.required') }),
    language: z.enum(LANGUAGES, { required_error: t('form.required'), invalid_type_error: t('form.required') }),
    conditionKey: z.string().min(1, t('form.required')),
    messageText: z.string().trim().min(1, t('form.required')).max(500, t('platform.common.maxChars', { count: 500 })),
    active: z.boolean(),
  });
type Values = z.infer<ReturnType<typeof schema>>;

export const BuddyTemplateSheet = () => {
  const { t } = useTranslation();
  const { id } = useParams();
  const navigate = useNavigate();
  const client = useQueryClient();
  const { modal } = App.useApp();
  const label = useLabels();
  const isNew = !id;
  const list = useQuery({ queryKey: [...keys.buddyTemplates, 'all'], queryFn: () => api.buddyTemplates({}), enabled: !isNew });
  const template = list.data?.find((row) => String(row.id) === id);
  const close = () => navigate('/platform/buddy-templates');
  const form = useForm<Values>({
    resolver: zodResolver(schema(t)),
    defaultValues: { conditionKey: 'ANY', messageText: '', active: true },
  });
  const category = useWatch({ control: form.control, name: 'category' });
  useEffect(() => {
    if (template)
      form.reset({
        category: template.category as Category,
        language: template.language as Values['language'],
        conditionKey: template.conditionKey ?? 'ANY',
        messageText: template.messageText ?? '',
        active: !!template.active,
      });
  }, [template]);
  useEffect(() => {
    // A condition of another category is not valid here: fall back to ANY
    if (category && !CONDITIONS[category].includes(form.getValues('conditionKey'))) form.setValue('conditionKey', 'ANY');
  }, [category]);

  const save = useMutation({
    mutationFn: (v: Values) =>
      isNew ? http.post<BuddyTemplate>('/platform/buddy-templates', v) : http.put<BuddyTemplate>(`/platform/buddy-templates/${id}`, v),
    onSuccess: () => {
      toast.success(isNew ? t('platform.buddy.created') : t('platform.buddy.updated'));
      invalidatePlatform(client);
    },
    onError: (error) => {
      if (toApiError(error).fieldErrors.length) applyServerErrors(error, form.setError);
      else handleActionError(error, client, t('platform.buddy.notFound'));
    },
  });
  const remove = useMutation({
    mutationFn: () => http.delete(`/platform/buddy-templates/${id}`),
    onSuccess: () => {
      toast.success(t('platform.buddy.deleted'));
      invalidatePlatform(client);
    },
    onError: (error) => handleActionError(error, client, t('platform.buddy.notFound')),
  });
  const done = save.isSuccess || remove.isSuccess;
  useEffect(() => {
    if (done) close();
  }, [done]);
  const confirmDelete = () =>
    modal.confirm({
      title: t('platform.buddy.deleteTitle'),
      content: t('platform.buddy.deleteBody'),
      okText: t('platform.buddy.delete'),
      okButtonProps: { danger: true },
      cancelText: t('common.cancel'),
      onOk: () => remove.mutateAsync(),
    });

  const submit = form.handleSubmit((v) => save.mutate(v));
  const loading = !isNew && list.isLoading;
  const missing = !isNew && !list.isLoading && !template;

  return (
    <ResponsiveSheet
      title={isNew ? t('platform.buddy.newTitle') : t('platform.buddy.editTitle')}
      onClose={close}
      dirty={form.formState.isDirty && !done}
      footer={
        !loading &&
        !missing && (
          <>
            {!isNew && (
              <Button danger size="large" loading={remove.isPending} onClick={confirmDelete}>
                {t('platform.buddy.delete')}
              </Button>
            )}
            <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
              {isNew ? t('platform.buddy.add') : t('platform.buddy.save')}
            </Button>
          </>
        )
      }
    >
      {loading ? (
        <PageSkeleton variant="form" />
      ) : missing ? (
        list.error ? (
          <QueryError error={list.error} onRetry={() => void list.refetch()} />
        ) : (
          <NotFoundBlock message={t('platform.buddy.notFound')} to="/platform/buddy-templates" label={t('platform.buddy.back')} />
        )
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <SelectField control={form.control} name="category" label={t('platform.buddy.category')} required
            options={CATEGORIES.map((c) => ({ value: c, label: label.category(c) }))} />
          <SelectField control={form.control} name="language" label={t('platform.buddy.language')} required
            options={LANGUAGES.map((l) => ({ value: l, label: label.language(l) }))} />
          <SelectField control={form.control} name="conditionKey" label={t('platform.buddy.condition')} hint={t('platform.buddy.conditionHint')}
            options={(category ? CONDITIONS[category] : ['ANY']).map((c) => ({ value: c, label: label.condition(c) }))} />
          <TextAreaField control={form.control} name="messageText" label={t('platform.buddy.message')} required maxLength={500}
            hint={t('platform.buddy.messageHint', { placeholders: PLACEHOLDERS })} />
          <SwitchField control={form.control} name="active" label={t('platform.buddy.activeLabel')} />
          <button type="submit" hidden />
        </form>
      )}
    </ResponsiveSheet>
  );
};

export default BuddyTemplatesPage;
