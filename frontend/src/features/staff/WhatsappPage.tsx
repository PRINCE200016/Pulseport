import { Suspense, useEffect, useMemo, useRef, useState } from 'react';
import { Outlet, useNavigate } from 'react-router-dom';
import type { TFunction } from 'i18next';
import { App, Button, Input, Segmented, Tag } from 'antd';
import type { TextAreaRef } from 'antd/es/input/TextArea';
import { CheckCircleFilled, EditOutlined, WhatsAppOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { EmptyState, PageHeader, PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { ResponsiveSheet } from '../../components/ui/controls';
import { Stagger } from '../../components/motion/motion';
import { FeatureGate } from '../../components/plans/features';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDateTime, formatDay } from '../../utils/format';
import { whatsappLink } from '../../utils/whatsapp';
import { useStaff } from './api';
import { BranchScope } from './components';
import './staff.css';

type Row = Schemas['WhatsappReminderRow'];
type Summary = Schemas['WhatsappSummary'];
type Template = Schemas['WhatsappTemplate'];
type Templates = Schemas['WhatsappTemplates'];

export const KINDS = ['RENEWAL_DUE', 'EXPIRED', 'BIRTHDAY', 'INACTIVE', 'NOT_COMING', 'FOLLOW_UP'] as const;
/** Days without a visit for the NOT_COMING list (#8), as on the attendance KPI. */
export const NOT_COMING_LIST_DAYS = 7;
export type Kind = (typeof KINDS)[number];
const LANGUAGES = ['AUTO', 'ENGLISH', 'HINDI'] as const;
type Language = (typeof LANGUAGES)[number];
const TEMPLATE_LANGUAGES = ['ENGLISH', 'HINDI'] as const;
type TemplateLanguage = (typeof TEMPLATE_LANGUAGES)[number];

const whatsappKeys = {
  summary: (branchId: string) => ['staff', 'whatsapp', 'summary', branchId] as const,
  list: (kind: Kind, branchId: string, language: Language) => ['staff', 'whatsapp', 'list', kind, branchId, language] as const,
  templates: ['staff', 'whatsapp', 'templates'] as const,
};

/** One line under the name: the facts behind the reminder. */
export const rowFacts = (t: TFunction, row: Row): string =>
  [
    // The plan, or for an enquiry what they are interested in
    row.planName,
    row.kind === 'RENEWAL_DUE' && row.date
      ? row.days === 0
        ? t('staff.whatsapp.endsToday')
        : t('staff.whatsapp.endsOn', { date: formatDay(row.date), count: row.days ?? 0 })
      : null,
    row.kind === 'EXPIRED' && row.date ? t('staff.whatsapp.endedOn', { date: formatDay(row.date), count: row.days ?? 0 }) : null,
    row.kind === 'BIRTHDAY' ? t('staff.whatsapp.birthdayToday') : null,
    row.kind === 'INACTIVE' && row.date ? t('staff.whatsapp.lastActive', { date: formatDay(row.date), count: row.days ?? 0 }) : null,
    // NOT_COMING (D77) is newer than the generated API types
    (row.kind as string) === 'NOT_COMING'
      ? row.date
        ? t('staff.whatsapp.lastVisit', { date: formatDay(row.date), count: row.days ?? 0 })
        : t('staff.whatsapp.neverCame')
      : null,
    row.kind === 'FOLLOW_UP' && row.date ? t('staff.whatsapp.followUp', { date: formatDay(row.date) }) : null,
  ]
    .filter(Boolean)
    .join(' · ');

/** Staff › WhatsApp reminders (M7.11, D50, D57): five lists, one tap opens WhatsApp with the message ready. */
export const WhatsappPage = () => (
  <FeatureGate feature="WHATSAPP_TOOLS">
    <Reminders />
  </FeatureGate>
);

const Reminders = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const navigate = useNavigate();
  const { values, set } = useUrlState(['list', 'branchId', 'lang'] as const);
  const branchId = isOwner ? values.branchId : '';
  const kind: Kind = (KINDS as readonly string[]).includes(values.list) ? (values.list as Kind) : 'RENEWAL_DUE';
  const language: Language = (LANGUAGES as readonly string[]).includes(values.lang) ? (values.lang as Language) : 'AUTO';

  const summary = useQuery({
    queryKey: whatsappKeys.summary(branchId),
    queryFn: () => http.get<Summary>('/manage/whatsapp/summary', { branchId }),
  });
  const kinds = KINDS.filter((k) => k !== 'FOLLOW_UP' || summary.data?.followUpsAvailable);
  const list = useQuery({
    queryKey: whatsappKeys.list(kind, branchId, language),
    queryFn: () =>
      http.get<Page<Row>>(`/manage/whatsapp/lists/${kind}`, {
        branchId,
        days: kind === 'NOT_COMING' ? NOT_COMING_LIST_DAYS : undefined,
        language: language === 'AUTO' ? undefined : language,
        size: 100,
      }),
  });
  const items = list.data?.items ?? [];
  const total = list.data?.totalItems ?? 0;

  return (
    <div className="pp-page">
      <PageHeader
        title={t('staff.whatsapp.title')}
        subtitle={t('staff.whatsapp.subtitle')}
        actions={
          <Button icon={<EditOutlined />} onClick={() => navigate('templates')}>
            {t('staff.whatsapp.templates')}
          </Button>
        }
      />
      <BranchScope />
      <div className="pp-scroll-x">
        <Segmented
          value={kind}
          onChange={(v) => set({ list: v === 'RENEWAL_DUE' ? null : String(v) })}
          aria-label={t('staff.whatsapp.listLabel')}
          options={kinds.map((k) => {
            const n = summary.data?.counts?.[k];
            return { value: k, label: n == null ? t(`staff.whatsapp.kind.${k}`) : `${t(`staff.whatsapp.kind.${k}`)} · ${n}` };
          })}
        />
      </div>
      <div className="pp-wa-language">
        <span id="pp-wa-language-label">{t('staff.whatsapp.language')}</span>
        <Segmented
          size="small"
          value={language}
          onChange={(v) => set({ lang: v === 'AUTO' ? null : String(v) })}
          aria-labelledby="pp-wa-language-label"
          options={LANGUAGES.map((l) => ({ value: l, label: t(`staff.whatsapp.lang.${l}`) }))}
        />
      </div>
      {list.isLoading ? (
        <PageSkeleton variant="list" />
      ) : list.error ? (
        <QueryError error={list.error} onRetry={() => void list.refetch()} />
      ) : !items.length ? (
        <EmptyState title={t(`staff.whatsapp.empty.${kind}`)} description={t('staff.whatsapp.emptyHint')} />
      ) : (
        <>
          <Stagger as="ul" className="pp-card-list__items pp-wa-list">
            {items.map((row) => (
              <ReminderCard key={`${row.targetId}-${row.refKey}`} row={row} showBranch={isOwner} queryKey={whatsappKeys.list(kind, branchId, language)} />
            ))}
          </Stagger>
          {total > items.length && <p className="pp-muted">{t('staff.whatsapp.firstHundred', { count: total })}</p>}
        </>
      )}
      <Suspense fallback={null}>
        <Outlet />
      </Suspense>
    </div>
  );
};

const ReminderCard = ({ row, showBranch, queryKey }: { row: Row; showBranch: boolean; queryKey: readonly unknown[] }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const send = useMutation({
    mutationFn: () => http.post<Schemas['WhatsappSend']>('/manage/whatsapp/sends', { kind: row.kind, targetId: row.targetId, refKey: row.refKey }),
    onSuccess: (sent) => {
      client.setQueryData<Page<Row>>(queryKey, (page) =>
        page && {
          ...page,
          items: page.items.map((r) =>
            r.targetId === row.targetId && r.refKey === row.refKey ? { ...r, sentAt: sent.sentAt, sentByName: sent.sentByName } : r,
          ),
        },
      );
    },
    // WhatsApp opened anyway; only the "sent" mark is missing
    onError: (error) => void message.warning(toApiError(error).message || t('staff.whatsapp.notRecorded')),
  });
  const facts = rowFacts(t, row);
  const titleId = `pp-wa-${row.kind}-${row.targetId}`;

  return (
    <article className="pp-list-card pp-wa-card" aria-labelledby={titleId}>
      <div className="pp-list-card__body">
        <span className="pp-list-card__top">
          <span className="pp-list-card__title" id={titleId}>
            {row.name}
          </span>
          {row.sentAt && (
            <Tag className="pp-wa-sent" icon={<CheckCircleFilled aria-hidden="true" />}>
              {t('staff.whatsapp.sent')}
            </Tag>
          )}
        </span>
        <span className="pp-list-card__meta">{[facts, showBranch ? row.branchName : null].filter(Boolean).join(' · ')}</span>
        <p className="pp-wa-message" lang={row.language === 'HINDI' ? 'hi' : 'en'}>
          {row.message}
        </p>
        {row.sentAt && (
          <span className="pp-list-card__meta">
            {t('staff.whatsapp.sentBy', { name: row.sentByName ?? '', time: formatDateTime(row.sentAt) })}
          </span>
        )}
      </div>
      <div className="pp-wa-card__actions">
        {row.phone ? (
          <a
            className={`pp-wa-button pp-pressable${row.sentAt ? ' pp-wa-button--again' : ''}`}
            href={whatsappLink(row.phone, row.message ?? '')}
            target="_blank"
            rel="noopener noreferrer"
            onClick={() => send.mutate()}
            aria-label={t(row.sentAt ? 'staff.whatsapp.sendAgainTo' : 'staff.whatsapp.sendTo', { name: row.name })}
          >
            <WhatsAppOutlined aria-hidden="true" /> {row.sentAt ? t('staff.whatsapp.sendAgain') : t('staff.whatsapp.send')}
          </a>
        ) : (
          <span className="pp-muted">{t('staff.whatsapp.noPhone')}</span>
        )}
      </div>
    </article>
  );
};

// ---- Templates -------------------------------------------------------------------------------

const SAMPLE = { name: 'Rahul', plan: 'Monthly', days: '7', branch: 'Kothrud' };

/** A date as the server writes it in messages: "23 Oct 2026", or "23 अक्तूबर 2026" in Hindi. */
export const messageDate = (date: Date, hindi: boolean) =>
  date.toLocaleDateString(hindi ? 'hi-IN' : 'en-GB', { day: 'numeric', month: hindi ? 'long' : 'short', year: 'numeric' });

/** The template with sample values, as a member would read it. */
export const previewMessage = (body: string, values: Record<string, string>) =>
  body.replace(/\{([^{}]*)\}/g, (match, key: string) => (key in values ? values[key]! : match));

/** Placeholders the server does not know, e.g. {amount}. */
export const unknownPlaceholders = (body: string, known: readonly string[]) =>
  [...body.matchAll(/\{([^{}]*)\}/g)].map((m) => m[1]!).filter((k) => !known.includes(k)).map((k) => `{${k}}`);

/** .../whatsapp/templates: every list's wording in English and Hindi; the Gym Owner edits, Branch Admins read. */
export const WhatsappTemplatesSheet = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const navigate = useNavigate();
  const close = () => navigate('..');
  const query = useQuery({ queryKey: whatsappKeys.templates, queryFn: () => http.get<Templates>('/manage/whatsapp/templates') });
  const [kind, setKind] = useState<Kind>('RENEWAL_DUE');
  const [language, setLanguage] = useState<TemplateLanguage>('ENGLISH');
  const [dirty, setDirty] = useState(false);
  const template = query.data?.templates?.find((x) => x.kind === kind && x.language === language);

  return (
    <ResponsiveSheet title={t('staff.whatsapp.templatesTitle')} onClose={close} dirty={dirty}>
      {query.isLoading ? (
        <PageSkeleton variant="form" />
      ) : query.error || !query.data ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <div className="pp-form-stack">
          {!isOwner && <p className="pp-muted pp-flush">{t('staff.whatsapp.ownerOnly')}</p>}
          <div className="pp-scroll-x">
            <Segmented
              value={kind}
              onChange={(v) => setKind(v as Kind)}
              aria-label={t('staff.whatsapp.listLabel')}
              options={KINDS.map((k) => ({ value: k, label: t(`staff.whatsapp.kind.${k}`) }))}
            />
          </div>
          <Segmented
            value={language}
            onChange={(v) => setLanguage(v as TemplateLanguage)}
            aria-label={t('staff.whatsapp.language')}
            options={TEMPLATE_LANGUAGES.map((l) => ({ value: l, label: t(`staff.whatsapp.lang.${l}`) }))}
          />
          {template && (
            <TemplateEditor
              key={`${kind}-${language}`}
              template={template}
              placeholders={query.data.placeholders ?? []}
              editable={isOwner}
              onDirty={setDirty}
            />
          )}
        </div>
      )}
    </ResponsiveSheet>
  );
};

const TemplateEditor = ({
  template,
  placeholders,
  editable,
  onDirty,
}: {
  template: Template;
  placeholders: string[];
  editable: boolean;
  onDirty: (dirty: boolean) => void;
}) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const [body, setBody] = useState(template.body ?? '');
  const [serverError, setServerError] = useState<string | null>(null);
  const area = useRef<TextAreaRef>(null);
  const dirty = body !== (template.body ?? '');
  useEffect(() => onDirty(dirty), [dirty, onDirty]);
  const unknown = useMemo(() => unknownPlaceholders(body, placeholders), [body, placeholders]);
  const tooLong = body.length > 600;
  const sample = useMemo(
    () => ({ ...SAMPLE, gym: t('staff.whatsapp.sampleGym'), date: messageDate(new Date(), template.language === 'HINDI') }),
    [t, template.language],
  );

  const save = useMutation({
    mutationFn: (text: string) => http.put<Template>(`/manage/whatsapp/templates/${template.kind}/${template.language}`, { body: text }),
    onSuccess: (saved) => {
      client.setQueryData<Templates>(whatsappKeys.templates, (all) =>
        all && {
          ...all,
          templates: all.templates?.map((x) => (x.kind === saved.kind && x.language === saved.language ? saved : x)),
        },
      );
      void client.invalidateQueries({ queryKey: ['staff', 'whatsapp', 'list'] });
      setBody(saved.body ?? '');
      setServerError(null);
      void message.success(saved.custom ? t('staff.whatsapp.templateSaved') : t('staff.whatsapp.templateReset'));
    },
    onError: (error) => {
      const apiError = toApiError(error);
      setServerError(apiError.fieldErrors?.find((f) => f.field === 'body')?.message ?? apiError.message ?? null);
    },
  });

  const insert = (key: string) => {
    const el = area.current?.resizableTextArea?.textArea;
    const token = `{${key}}`;
    const start = el?.selectionStart ?? body.length;
    const end = el?.selectionEnd ?? body.length;
    setBody(body.slice(0, start) + token + body.slice(end));
    requestAnimationFrame(() => {
      el?.focus();
      el?.setSelectionRange(start + token.length, start + token.length);
    });
  };

  const error = serverError ?? (unknown.length ? t('staff.whatsapp.unknownPlaceholder', { list: unknown.join(', ') }) : tooLong ? t('staff.whatsapp.tooLong') : null);

  return (
    <div className="pp-form-stack">
      <div className="pp-field">
        <label htmlFor="pp-wa-template" className="pp-field__label">
          {t('staff.whatsapp.message')} {!template.custom && <Tag>{t('staff.whatsapp.builtIn')}</Tag>}
        </label>
        <Input.TextArea
          id="pp-wa-template"
          ref={area}
          value={body}
          onChange={(e) => {
            setBody(e.target.value);
            setServerError(null);
          }}
          readOnly={!editable}
          autoSize={{ minRows: 4, maxRows: 10 }}
          lang={template.language === 'HINDI' ? 'hi' : 'en'}
          status={error ? 'error' : undefined}
          aria-invalid={!!error}
          aria-describedby="pp-wa-template-help"
          showCount
          maxLength={600}
        />
        {error ? (
          <p className="pp-field__error" role="alert" id="pp-wa-template-help">
            {error}
          </p>
        ) : (
          <p className="pp-field__hint" id="pp-wa-template-help">
            {t('staff.whatsapp.placeholderHint')}
          </p>
        )}
      </div>
      {editable && (
        <div className="pp-wa-chips" role="group" aria-label={t('staff.whatsapp.insert')}>
          {placeholders.map((p) => (
            <Button key={p} size="small" onClick={() => insert(p)}>{`{${p}}`}</Button>
          ))}
        </div>
      )}
      <section className="pp-wa-preview" aria-label={t('staff.whatsapp.preview')}>
        <h4 className="pp-wa-preview__title">{t('staff.whatsapp.preview')}</h4>
        <p className="pp-wa-message" lang={template.language === 'HINDI' ? 'hi' : 'en'}>
          {previewMessage(body, sample)}
        </p>
      </section>
      {editable && (
        <div className="pp-wa-template-actions">
          {template.custom && (
            <Button onClick={() => save.mutate('')} disabled={save.isPending}>
              {t('staff.whatsapp.resetTemplate')}
            </Button>
          )}
          <Button
            type="primary"
            loading={save.isPending}
            disabled={!dirty || !!unknown.length || tooLong || !body.trim()}
            onClick={() => save.mutate(body)}
          >
            {t('staff.whatsapp.saveTemplate')}
          </Button>
        </div>
      )}
    </div>
  );
};
