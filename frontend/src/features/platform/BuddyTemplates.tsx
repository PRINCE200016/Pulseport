import { useEffect, useRef, useState } from 'react';
import { Outlet, useNavigate, useParams } from 'react-router-dom';
import { Button, Input, Select, type TableColumnsType } from 'antd';
import type { TextAreaRef } from 'antd/es/input/TextArea';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import type { TFunction } from 'i18next';
import { useTranslation } from 'react-i18next';
import { http, type Page, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import { StatusTag } from '../../components/StatusTag';
import { ListCard, PageHeader, PageSkeleton } from '../../components/ui/Page';
import { DataTable, QueryError, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { ConfirmDangerModal, FilterBar, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { applyServerErrors, FieldShell, SegmentedField, SelectField } from '../../components/form/form';
import { useUrlState } from '../../hooks/useUrlState';
import { formatNumber } from '../../utils/format';
import { handleActionError, invalidatePlatform } from './api';
import { NotFoundBlock, SwitchField } from './shared';
import './platform.css';

type Template = Schemas['BuddyTemplateDto'];

export const CATEGORIES = ['LOG_REACTION', 'MORNING', 'COMEBACK', 'STREAK', 'GOAL_HIT', 'LIMIT_REACHED'] as const;
export const LANGUAGES = ['HINGLISH', 'HINDI', 'ENGLISH'] as const;
export const CONDITIONS = ['ANY', 'STEPS_GTE_10000', 'STEPS_LT_3000', 'SLEEP_LT_360', 'SLEEP_GTE_420', 'WATER_GTE_8', 'WORKOUT_DONE'] as const;
/** The only placeholders the backend accepts in messageText. */
export const PLACEHOLDERS = ['buddy_name', 'streak', 'days', 'steps'] as const;

const BASE = '/platform/buddy-templates';
const templateKey = (id: string) => ['platform', 'buddy-templates', 'one', id];

/** Sample values for the live preview. */
export const previewText = (text: string, sample: Record<(typeof PLACEHOLDERS)[number], string>) =>
  text.replace(/\{(\w+)\}/g, (match, name: string) => (name in sample ? sample[name as keyof typeof sample] : match));

/** Placeholders in the text that the backend would reject. */
export const unknownPlaceholders = (text: string) =>
  [...text.matchAll(/\{(\w*)\}/g)].map((m) => m[1]!).filter((name) => !(PLACEHOLDERS as readonly string[]).includes(name));

/** Pre-written Pulse Buddy messages used without AI calls (platform, M5.2). */
const BuddyTemplatesPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['category', 'language', 'active'] as const);
  const query = usePagedQuery<Template>({
    queryKey: ['platform', 'buddy-templates', values],
    fetchPage: (p) => http.get<Page<Template>>(BASE, { ...values, page: p, sort: 'category,asc' }),
    page,
    accumulate: compact,
  });
  const open = (row: Template) => navigate(`${BASE}/${row.id}`);
  const add = () => navigate(`${BASE}/new`);
  const filtered = Object.values(values).some(Boolean);

  const select = (options: { value: string; label: string }[]) => (value: string, onChange: (value: string) => void) => (
    <Select value={value} onChange={onChange} options={[{ value: '', label: t('filters.all') }, ...options]} popupMatchSelectWidth={false} />
  );
  const categoryLabel = (c?: string) => t(`platform.buddy.category.${c}`);
  const languageLabel = (l?: string) => t(`platform.buddy.language.${l}`);
  const conditionLabel = (c?: string) => t(`platform.buddy.condition.${c ?? 'ANY'}`);
  const status = (row: Template) => <StatusTag status={row.active ? 'ACTIVE' : 'INACTIVE'} />;

  const columns: TableColumnsType<Template> = [
    { title: t('platform.buddy.message'), dataIndex: 'messageText', ellipsis: true, width: '40%' },
    { title: t('platform.buddy.categoryLabel'), dataIndex: 'category', render: categoryLabel },
    { title: t('platform.buddy.languageLabel'), dataIndex: 'language', render: languageLabel },
    { title: t('platform.buddy.conditionLabel'), dataIndex: 'conditionKey', render: conditionLabel },
    { title: t('platform.gyms.col.status'), key: 'active', render: (_, row) => status(row) },
  ];

  return (
    <div className="pp-page">
      <PageHeader
        title={t('platform.buddy.title')}
        subtitle={t('platform.buddy.subtitle')}
        actions={!compact && <Button type="primary" onClick={add}>{t('platform.buddy.add')}</Button>}
      />
      <FilterBar
        values={values}
        onApply={set}
        filters={[
          {
            key: 'category',
            label: t('platform.buddy.categoryLabel'),
            chip: categoryLabel,
            render: select(CATEGORIES.map((c) => ({ value: c, label: categoryLabel(c) }))),
          },
          {
            key: 'language',
            label: t('platform.buddy.languageLabel'),
            chip: languageLabel,
            render: select(LANGUAGES.map((l) => ({ value: l, label: languageLabel(l) }))),
          },
          {
            key: 'active',
            label: t('platform.gyms.col.status'),
            chip: (v) => t(v === 'true' ? 'statusNames.ACTIVE' : 'statusNames.INACTIVE'),
            render: select([
              { value: 'true', label: t('statusNames.ACTIVE') },
              { value: 'false', label: t('statusNames.INACTIVE') },
            ]),
          },
        ]}
      />
      <DataTable<Template>
        columns={columns}
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        onRowClick={open}
        caption={t('platform.buddy.title')}
        empty={
          filtered
            ? { title: t('platform.buddy.noMatch'), action: <Button onClick={() => set({ category: null, language: null, active: null })}>{t('platform.common.clearFilters')}</Button> }
            : { title: t('platform.buddy.empty'), action: <Button onClick={add}>{t('platform.buddy.add')}</Button> }
        }
        mobileRender={(row) => (
          <ListCard
            to={`${BASE}/${row.id}`}
            title={<span title={row.messageText}>{row.messageText}</span>}
            status={status(row)}
            meta={`${categoryLabel(row.category)} · ${languageLabel(row.language)}`}
            keyValue={conditionLabel(row.conditionKey)}
          />
        )}
      />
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
    conditionKey: z.enum(CONDITIONS),
    messageText: z.string().trim().min(1, t('form.required')).max(500, t('platform.common.maxChars', { count: 500 })),
    active: z.boolean(),
  });
type Values = z.infer<ReturnType<typeof schema>>;

/** Create (route `new`) or edit (`:id`) sheet with placeholder chips and a live preview. */
export const BuddyTemplateSheet = () => {
  const { t } = useTranslation();
  const { id } = useParams();
  const navigate = useNavigate();
  const client = useQueryClient();
  const isNew = !id;
  const close = () => navigate(BASE);
  const template = useQuery({ queryKey: templateKey(id ?? ''), queryFn: () => http.get<Template>(`${BASE}/${id}`), enabled: !isNew });
  const form = useForm<Values>({
    resolver: zodResolver(schema(t)),
    defaultValues: { language: 'HINGLISH', conditionKey: 'ANY', messageText: '', active: true },
  });
  useEffect(() => {
    const v = template.data;
    if (v) form.reset({ category: v.category, language: v.language, conditionKey: v.conditionKey ?? 'ANY', messageText: v.messageText ?? '', active: !!v.active });
  }, [template.data]);
  const [confirm, setConfirm] = useState<'deactivate' | 'delete' | null>(null);
  const textRef = useRef<TextAreaRef>(null);
  const text = useWatch({ control: form.control, name: 'messageText' }) ?? '';
  const unknown = unknownPlaceholders(text);

  const done = (message: string) => {
    toast.success(message);
    invalidatePlatform(client);
  };
  const save = useMutation({
    mutationFn: (v: Values) => (isNew ? http.post<Template>(BASE, v) : http.put<Template>(`${BASE}/${id}`, v)),
    onSuccess: (_, v) =>
      done(isNew ? t('platform.buddy.created') : !v.active && template.data?.active ? t('platform.buddy.deactivated') : t('platform.buddy.updated')),
    onError: (error) => {
      if (toApiError(error).fieldErrors.length) applyServerErrors(error, form.setError);
      else handleActionError(error, client, t('platform.buddy.notFound'));
    },
  });
  const remove = useMutation({
    mutationFn: () => http.delete(`${BASE}/${id}`),
    onSuccess: () => done(t('platform.buddy.deleted')),
    onError: (error) => {
      setConfirm(null);
      handleActionError(error, client, t('platform.buddy.notFound'));
    },
  });

  // After the render that turns `dirty` off, so the unsaved-changes guard lets the sheet go
  useEffect(() => {
    if (save.isSuccess || remove.isSuccess) close();
  }, [save.isSuccess, remove.isSuccess]);

  // Puts the placeholder at the cursor (or the end) and keeps typing there
  const insert = (name: string) => {
    const el = textRef.current?.resizableTextArea?.textArea;
    const token = `{${name}}`;
    const start = el?.selectionStart ?? text.length;
    const end = el?.selectionEnd ?? text.length;
    form.setValue('messageText', `${text.slice(0, start)}${token}${text.slice(end)}`, { shouldDirty: true, shouldValidate: form.formState.isSubmitted });
    requestAnimationFrame(() => {
      el?.focus();
      el?.setSelectionRange(start + token.length, start + token.length);
    });
  };

  const submit = form.handleSubmit((v) => save.mutate(v));
  const loading = !isNew && template.isLoading;
  const missing = !isNew && !template.isLoading && !template.data;
  const sample = { buddy_name: 'Pulsy', streak: formatNumber(5), days: formatNumber(3), steps: formatNumber(8240) };

  return (
    <ResponsiveSheet
      title={isNew ? t('platform.buddy.newTitle') : t('platform.buddy.editTitle')}
      onClose={close}
      dirty={form.formState.isDirty && !save.isSuccess && !remove.isSuccess}
      footer={
        !loading &&
        !missing && (
          <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
            {isNew ? t('platform.buddy.add') : t('platform.buddy.save')}
          </Button>
        )
      }
    >
      {loading ? (
        <PageSkeleton variant="form" />
      ) : missing ? (
        toApiError(template.error).code === 'NOT_FOUND' ? (
          <NotFoundBlock message={t('platform.buddy.notFound')} to={BASE} label={t('platform.buddy.back')} />
        ) : (
          <QueryError error={template.error} onRetry={() => void template.refetch()} />
        )
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <SelectField
            control={form.control}
            name="category"
            label={t('platform.buddy.categoryLabel')}
            placeholder={t('platform.buddy.choose')}
            options={CATEGORIES.map((c) => ({ value: c, label: t(`platform.buddy.category.${c}`) }))}
          />
          <SegmentedField
            control={form.control}
            name="language"
            label={t('platform.buddy.languageLabel')}
            options={LANGUAGES.map((l) => ({ value: l, label: t(`platform.buddy.language.${l}`) }))}
          />
          <SelectField
            control={form.control}
            name="conditionKey"
            label={t('platform.buddy.conditionLabel')}
            hint={t('platform.buddy.conditionHint')}
            options={CONDITIONS.map((c) => ({ value: c, label: t(`platform.buddy.condition.${c}`) }))}
          />
          <Controller
            control={form.control}
            name="messageText"
            render={({ field, fieldState }) => (
              <FieldShell
                label={t('platform.buddy.message')}
                hint={unknown.length ? t('platform.buddy.unknownPlaceholder', { names: unknown.map((n) => `{${n}}`).join(', ') }) : t('platform.buddy.messageHint')}
                error={fieldState.error?.message}
              >
                {({ inputId, describedBy, invalid }) => (
                  <Input.TextArea
                    {...field}
                    ref={(el) => {
                      field.ref(el);
                      (textRef as { current: TextAreaRef | null }).current = el;
                    }}
                    id={inputId}
                    maxLength={500}
                    showCount
                    autoSize={{ minRows: 3, maxRows: 8 }}
                    status={invalid ? 'error' : undefined}
                    aria-invalid={invalid}
                    aria-describedby={describedBy}
                  />
                )}
              </FieldShell>
            )}
          />
          <div className="pp-buddy-chips" role="group" aria-label={t('platform.buddy.insertLabel')}>
            {PLACEHOLDERS.map((name) => (
              <Button key={name} size="small" shape="round" onClick={() => insert(name)} aria-label={t('platform.buddy.insert', { name: `{${name}}` })}>
                {`{${name}}`}
              </Button>
            ))}
          </div>
          <div className="pp-field">
            <span className="pp-field__label">{t('platform.buddy.preview')}</span>
            <p className="pp-buddy-preview" aria-live="polite">
              {text.trim() ? previewText(text, sample) : <span className="pp-muted">{t('platform.buddy.previewEmpty')}</span>}
            </p>
          </div>
          <SwitchField control={form.control} name="active" label={t('platform.buddy.activeLabel')} hint={t('platform.buddy.activeHint')} />
          <button type="submit" hidden />
          {!isNew && (
            <div className="pp-surface pp-danger-zone pp-buddy-danger">
              {template.data?.active && (
                <Button onClick={() => setConfirm('deactivate')}>{t('platform.buddy.deactivate')}</Button>
              )}
              <Button danger onClick={() => setConfirm('delete')}>
                {t('platform.buddy.delete')}
              </Button>
            </div>
          )}
        </form>
      )}
      <ConfirmDangerModal
        open={confirm === 'deactivate'}
        title={t('platform.buddy.deactivateTitle')}
        consequences={[t('platform.buddy.deactivateBody')]}
        confirmText={t('platform.buddy.deactivate')}
        loading={save.isPending}
        onConfirm={() => {
          setConfirm(null);
          const v = template.data!;
          save.mutate({ category: v.category!, language: v.language!, conditionKey: v.conditionKey ?? 'ANY', messageText: v.messageText ?? '', active: false });
        }}
        onCancel={() => setConfirm(null)}
      />
      <ConfirmDangerModal
        open={confirm === 'delete'}
        title={t('platform.buddy.deleteTitle')}
        consequences={[t('platform.buddy.deleteBody')]}
        confirmText={t('platform.buddy.delete')}
        loading={remove.isPending}
        onConfirm={() => remove.mutate()}
        onCancel={() => setConfirm(null)}
      />
    </ResponsiveSheet>
  );
};

export default BuddyTemplatesPage;
