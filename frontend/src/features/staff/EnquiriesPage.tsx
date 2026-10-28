import { Suspense, useEffect, useMemo, useState } from 'react';
import { Link, Outlet, useNavigate, useParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import type { TFunction } from 'i18next';
import { App, Button, Input, Segmented } from 'antd';
import {
  CalendarOutlined,
  EditOutlined,
  GiftOutlined,
  PhoneOutlined,
  PlusOutlined,
  SearchOutlined,
  ShareAltOutlined,
  UserAddOutlined,
  WhatsAppOutlined,
} from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page, type Schemas } from '../../api/http';
import { EmptyState, PageHeader, PageSkeleton } from '../../components/ui/Page';
import { QueryError, useIsCompact } from '../../components/ui/data';
import { ReasonModal, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { StatusTag } from '../../components/StatusTag';
import { Stagger } from '../../components/motion/motion';
import { FeatureGate } from '../../components/plans/features';
import { applyServerErrors, DateField, SelectField, TextAreaField, TextField } from '../../components/form/form';
import { useUrlState } from '../../hooks/useUrlState';
import { useDebouncedValue } from '../../hooks/useDebouncedValue';
import { formatDateTime, formatDay, isoToday } from '../../utils/format';
import { whatsappLink } from '../../utils/whatsapp';
import { addDays, staffKeys, useOwnerBranches, useStaff, type Enquiry, type EnquiryDetail, type EnquirySummary } from './api';
import { BranchScope } from './components';
import './staff.css';

const VIEWS = ['DUE', 'OPEN', 'TRIAL', 'JOINED', 'LOST'] as const;
type View = (typeof VIEWS)[number];
const SOURCES = ['WALK_IN', 'PHONE', 'INSTAGRAM', 'WHATSAPP', 'REFERRAL', 'WEBSITE', 'OTHER'] as const;
const INDIAN_MOBILE = /^[6-9]\d{9}$/;

const invalidateEnquiries = (client: ReturnType<typeof useQueryClient>) =>
  void client.invalidateQueries({ queryKey: ['staff', 'enquiries'] });

/** When the next follow-up is, in words: overdue, today, tomorrow or a date. */
const useFollowUpText = () => {
  const { t } = useTranslation();
  const today = isoToday();
  return (e: Enquiry) => {
    if (!e.nextFollowUp) return null;
    if (e.overdue) return t('staff.enquiries.overdueSince', { date: formatDay(e.nextFollowUp) });
    if (e.nextFollowUp === today) return t('staff.enquiries.followToday');
    if (e.nextFollowUp === addDays(today, 1)) return t('staff.enquiries.followTomorrow');
    return t('staff.enquiries.followOn', { date: formatDay(e.nextFollowUp) });
  };
};

/** Enquiries (M7.2): follow-ups due first, then the pipeline by status; add, open and act from here. */
export const EnquiriesPage = () => (
  <FeatureGate feature="ENQUIRIES">
    <EnquiriesList />
  </FeatureGate>
);

const EnquiriesList = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const compact = useIsCompact();
  const navigate = useNavigate();
  const { values, set } = useUrlState(['view', 'branchId', 'q'] as const);
  const view: View = (VIEWS as readonly string[]).includes(values.view) ? (values.view as View) : 'DUE';
  const branchId = isOwner ? values.branchId : '';
  const [search, setSearch] = useState(values.q);
  const q = useDebouncedValue(search.trim(), 300);
  useEffect(() => {
    if (q !== values.q) set({ q: q || null });
  }, [q]);
  const followText = useFollowUpText();

  const summary = useQuery({
    queryKey: staffKeys.enquirySummary(branchId),
    queryFn: () => http.get<EnquirySummary>('/manage/enquiries/summary', { branchId }),
  });
  const list = useQuery({
    queryKey: staffKeys.enquiries(view, branchId, values.q),
    queryFn: () => http.get<Page<Enquiry>>('/manage/enquiries', { view, branchId, q: values.q, size: 100 }),
  });
  const s = summary.data;
  const count = (v: View) =>
    !s ? undefined : v === 'DUE' ? (s.dueToday ?? 0) + (s.overdue ?? 0) : v === 'OPEN' ? s.open : s.byStatus?.[v];
  const items = list.data?.items ?? [];
  const addButton = (
    <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate('new')}>
      {t('staff.enquiries.add')}
    </Button>
  );

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.enquiries.title')} subtitle={t('staff.enquiries.subtitle')} actions={compact ? undefined : addButton} />
      <BranchScope />
      <div className="pp-scroll-x">
        <Segmented
          value={view}
          onChange={(v) => set({ view: v === 'DUE' ? null : String(v) })}
          aria-label={t('staff.enquiries.viewLabel')}
          options={VIEWS.map((v) => {
            const n = count(v);
            return { value: v, label: n == null ? t(`staff.enquiries.view.${v}`) : `${t(`staff.enquiries.view.${v}`)} · ${n}` };
          })}
        />
      </div>
      <Input
        allowClear
        size="large"
        prefix={<SearchOutlined aria-hidden="true" />}
        placeholder={t('staff.enquiries.search')}
        aria-label={t('staff.enquiries.search')}
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />
      {list.isLoading ? (
        <PageSkeleton variant="list" />
      ) : list.error ? (
        <QueryError error={list.error} onRetry={() => void list.refetch()} />
      ) : !items.length ? (
        <EmptyState
          title={values.q ? t('staff.enquiries.noMatch') : t(`staff.enquiries.empty.${view}`)}
          description={view === 'DUE' && !values.q ? t('staff.enquiries.emptyHint') : undefined}
          action={
            view === 'DUE' && !values.q ? (
              <Link className="pp-button-link pp-pressable" to="new">
                {t('staff.enquiries.add')}
              </Link>
            ) : undefined
          }
        />
      ) : (
        <Stagger as="ul" className="pp-card-list__items pp-enquiry-list">
          {items.map((e) => (
            <article key={e.id} className="pp-list-card pp-enquiry-card" aria-labelledby={`pp-enq-${e.id}`}>
              <Link to={String(e.id)} className="pp-list-card__body pp-pressable">
                <span className="pp-list-card__top">
                  <span className="pp-list-card__title" id={`pp-enq-${e.id}`}>
                    {e.name}
                  </span>
                  <StatusTag status={e.status ?? 'NEW'} />
                </span>
                <span className="pp-list-card__meta">
                  {[t(`staff.enquiries.source.${e.source}`), isOwner ? e.branchName : null, e.interest].filter(Boolean).join(' · ')}
                </span>
                {followText(e) && (
                  <span className={`pp-list-card__key pp-enquiry-card__follow${e.overdue ? ' pp-enquiry-card__follow--late' : ''}`}>
                    <CalendarOutlined aria-hidden="true" /> {followText(e)}
                  </span>
                )}
              </Link>
              <div className="pp-list-card__actions pp-enquiry-card__actions">
                <a className="pp-icon-btn pp-pressable" href={`tel:${e.phone}`} aria-label={t('staff.call', { name: e.name })}>
                  <PhoneOutlined aria-hidden="true" />
                </a>
                <a
                  className="pp-icon-btn pp-pressable pp-whatsapp"
                  href={whatsappLink(e.phone, t('staff.enquiries.waHello', { name: e.name }))}
                  target="_blank"
                  rel="noopener noreferrer"
                  aria-label={t('staff.enquiries.whatsapp', { name: e.name })}
                >
                  <WhatsAppOutlined aria-hidden="true" />
                </a>
              </div>
            </article>
          ))}
        </Stagger>
      )}
      {compact && <StickyActionBar>{addButton}</StickyActionBar>}
      <Suspense fallback={null}>
        <Outlet />
      </Suspense>
    </div>
  );
};

const formSchema = (t: TFunction, needBranch: boolean) =>
  z
    .object({
      name: z.string().trim().min(1, t('form.required')).max(100),
      phone: z.string().trim().regex(INDIAN_MOBILE, t('staff.enquiries.phoneRule')),
      email: z.union([z.literal(''), z.string().trim().email(t('staff.enquiries.emailRule'))]).optional(),
      source: z.enum(SOURCES),
      interest: z.string().max(200).optional(),
      nextFollowUp: z.string().nullable().optional(),
      note: z.string().max(500).optional(),
      branchId: z.string().nullable().optional(),
    })
    .refine((v) => !needBranch || !!v.branchId, { path: ['branchId'], message: t('staff.enquiries.branchRequired') });
type EnquiryForm = z.infer<ReturnType<typeof formSchema>>;

/** .../enquiries/new and .../enquiries/:id/edit: contact details, source, interest and the next follow-up. */
export const EnquirySheet = () => {
  const { t } = useTranslation();
  const { id } = useParams();
  const isNew = !id;
  const { isOwner, base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const branches = useOwnerBranches(isOwner && isNew);
  const { values } = useUrlState(['branchId'] as const);
  const existing = useQuery({
    queryKey: staffKeys.enquiry(id ?? ''),
    queryFn: () => http.get<EnquiryDetail>(`/manage/enquiries/${id}`),
    enabled: !isNew,
  });
  const close = () => navigate(isNew ? `${base}/enquiries` : `${base}/enquiries/${id}`);
  const schema = useMemo(() => formSchema(t, isOwner && isNew), [t, isOwner, isNew]);
  const { control, handleSubmit, setError, reset, formState } = useForm<EnquiryForm>({
    resolver: zodResolver(schema),
    defaultValues: { name: '', phone: '', email: '', source: 'WALK_IN', interest: '', nextFollowUp: null, note: '', branchId: values.branchId || null },
  });
  useEffect(() => {
    const e = existing.data?.enquiry;
    if (e)
      reset({ name: e.name ?? '', phone: e.phone ?? '', email: e.email ?? '', source: e.source ?? 'WALK_IN', interest: e.interest ?? '', nextFollowUp: e.nextFollowUp ?? null });
  }, [existing.data, reset]);

  const save = useMutation({
    mutationFn: (v: EnquiryForm) => {
      const body = {
        name: v.name.trim(),
        phone: v.phone.trim(),
        email: v.email?.trim() || undefined,
        source: v.source,
        interest: v.interest?.trim() || undefined,
        nextFollowUp: v.nextFollowUp || undefined,
      };
      return isNew
        ? http.post<Enquiry>('/manage/enquiries', { ...body, note: v.note?.trim() || undefined, branchId: v.branchId ? Number(v.branchId) : undefined })
        : http.put<Enquiry>(`/manage/enquiries/${id}`, body);
    },
    onSuccess: () => {
      void message.success(isNew ? t('staff.enquiries.added') : t('staff.enquiries.saved'), 2.5);
      invalidateEnquiries(client);
    },
    onError: (error) => {
      const apiError = applyServerErrors(error, setError, { toastOther: false });
      if (!apiError.fieldErrors.length) void message.error(apiError.message ?? t('errors.generic'), 5);
    },
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);
  const submit = handleSubmit((v) => save.mutate(v));
  const today = isoToday();

  return (
    <ResponsiveSheet
      title={isNew ? t('staff.enquiries.add') : t('staff.enquiries.edit')}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit} disabled={!isNew && !existing.data}>
          {isNew ? t('staff.enquiries.add') : t('staff.enquiries.save')}
        </Button>
      }
    >
      {!isNew && existing.isLoading ? (
        <PageSkeleton variant="form" />
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <TextField control={control} name="name" label={t('staff.enquiries.name')} maxLength={100} autoComplete="off" />
          <TextField control={control} name="phone" label={t('staff.enquiries.phone')} inputMode="tel" maxLength={10} addonBefore="+91" />
          <TextField control={control} name="email" label={t('staff.enquiries.email')} required={false} inputMode="email" />
          {isOwner && isNew && (
            <SelectField
              control={control}
              name="branchId"
              label={t('owner.common.branch')}
              placeholder={t('owner.common.chooseBranch')}
              loading={branches.isLoading}
              options={(branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE').map((b) => ({ value: String(b.id), label: b.name ?? '' }))}
            />
          )}
          <SelectField
            control={control}
            name="source"
            label={t('staff.enquiries.sourceLabel')}
            options={SOURCES.map((s) => ({ value: s, label: t(`staff.enquiries.source.${s}`) }))}
          />
          <TextField control={control} name="interest" label={t('staff.enquiries.interest')} hint={t('staff.enquiries.interestHint')} required={false} maxLength={200} />
          <DateField control={control} name="nextFollowUp" label={t('staff.enquiries.nextFollowUp')} required={false} minDate={today} />
          {isNew && <TextAreaField control={control} name="note" label={t('staff.enquiries.firstNote')} required={false} maxLength={500} />}
        </form>
      )}
    </ResponsiveSheet>
  );
};

/** .../enquiries/:id: contact, status actions, the trial pass and the notes timeline. */
export const EnquiryDetailSheet = () => {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const { base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const followText = useFollowUpText();
  const [losing, setLosing] = useState(false);
  const [trialDays, setTrialDays] = useState(3);
  const [note, setNote] = useState('');
  const [noteDate, setNoteDate] = useState('');
  const query = useQuery({ queryKey: staffKeys.enquiry(id), queryFn: () => http.get<EnquiryDetail>(`/manage/enquiries/${id}`) });
  const e = query.data?.enquiry;
  const close = () => navigate(`${base}/enquiries`);
  const done = (text: string) => {
    void message.success(text, 2.5);
    invalidateEnquiries(client);
  };
  const fail = (error: unknown) => {
    const apiError = applyServerErrors(error, () => undefined, { toastOther: false });
    void message.error(apiError.fieldErrors[0]?.message ?? apiError.message ?? t('errors.generic'), 5);
  };
  const status = useMutation({
    mutationFn: (body: { status: string; lostReason?: string; nextFollowUp?: string }) => http.patch<Enquiry>(`/manage/enquiries/${id}/status`, body),
    onSuccess: () => {
      setLosing(false);
      done(t('staff.enquiries.saved'));
    },
    onError: fail,
  });
  const trial = useMutation({
    mutationFn: () => http.post<Enquiry>(`/manage/enquiries/${id}/trial`, { days: trialDays }),
    onSuccess: () => done(t('staff.enquiries.trialStarted')),
    onError: fail,
  });
  const addNote = useMutation({
    mutationFn: () => http.post(`/manage/enquiries/${id}/notes`, { note: note.trim(), nextFollowUp: noteDate || undefined }),
    onSuccess: () => {
      setNote('');
      setNoteDate('');
      done(t('staff.enquiries.noteAdded'));
    },
    onError: fail,
  });

  const open = e && ['NEW', 'FOLLOW_UP', 'TRIAL'].includes(e.status ?? '');
  const trialText = e?.trialCode
    ? t('staff.enquiries.trialShare', { name: e.name, code: e.trialCode, from: formatDay(e.trialStart), to: formatDay(e.trialEnd) })
    : '';
  const share = async () => {
    try {
      if (navigator.share) await navigator.share({ text: trialText });
      else {
        await navigator.clipboard.writeText(trialText);
        void message.success(t('staff.enquiries.copied'), 2);
      }
    } catch {
      // the share sheet was closed
    }
  };

  return (
    <ResponsiveSheet title={e?.name ?? t('staff.enquiries.title')} onClose={close}>
      {query.isLoading ? (
        <PageSkeleton variant="detail" />
      ) : query.error || !e ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <div className="pp-form-stack pp-enquiry-detail">
          <div className="pp-enquiry-detail__head">
            <StatusTag status={e.status ?? 'NEW'} />
            {followText(e) && <span className={e.overdue ? 'pp-enquiry-card__follow--late' : 'pp-muted'}>{followText(e)}</span>}
          </div>
          <div className="pp-enquiry-detail__contact">
            <a className="pp-button-link pp-pressable" href={`tel:${e.phone}`}>
              <PhoneOutlined aria-hidden="true" /> {t('staff.enquiries.callNow')}
            </a>
            <a
              className="pp-landing__secondary pp-pressable pp-whatsapp-button"
              href={whatsappLink(e.phone, t('staff.enquiries.waHello', { name: e.name }))}
              target="_blank"
              rel="noopener noreferrer"
            >
              <WhatsAppOutlined aria-hidden="true" /> WhatsApp
            </a>
          </div>
          <dl className="pp-kv">
            <div>
              <dt>{t('staff.enquiries.phone')}</dt>
              <dd>{e.phone}</dd>
            </div>
            {e.email && (
              <div>
                <dt>{t('staff.enquiries.email')}</dt>
                <dd>{e.email}</dd>
              </div>
            )}
            <div>
              <dt>{t('staff.enquiries.sourceLabel')}</dt>
              <dd>{t(`staff.enquiries.source.${e.source}`)}</dd>
            </div>
            <div>
              <dt>{t('owner.common.branch')}</dt>
              <dd>{e.branchName}</dd>
            </div>
            {e.interest && (
              <div>
                <dt>{t('staff.enquiries.interest')}</dt>
                <dd>{e.interest}</dd>
              </div>
            )}
            {e.lostReason && (
              <div>
                <dt>{t('staff.enquiries.lostReason')}</dt>
                <dd>{e.lostReason}</dd>
              </div>
            )}
          </dl>

          {e.trialCode && (
            <section className="pp-trial-pass" aria-label={t('staff.enquiries.trialPass')}>
              <GiftOutlined className="pp-trial-pass__icon" aria-hidden="true" />
              <div className="pp-trial-pass__text">
                <span className="pp-trial-pass__code pp-stat">{e.trialCode}</span>
                <span>{t('staff.enquiries.trialDates', { from: formatDay(e.trialStart), to: formatDay(e.trialEnd) })}</span>
              </div>
              <Button icon={<ShareAltOutlined />} onClick={() => void share()}>
                {t('staff.enquiries.share')}
              </Button>
            </section>
          )}
          {e.trialCode && <TrialVisits enquiryId={e.id!} />}

          <div className="pp-enquiry-detail__actions">
            {open && (
              <Button
                type="primary"
                icon={<UserAddOutlined />}
                onClick={() =>
                  navigate(`${base}/members/new`, {
                    state: { fromEnquiry: { id: e.id, name: e.name, phone: e.phone, email: e.email, branchId: e.branchId } },
                  })
                }
              >
                {t('staff.enquiries.convert')}
              </Button>
            )}
            {open && (
              <div className="pp-enquiry-detail__trial">
                <Segmented
                  value={trialDays}
                  onChange={(v) => setTrialDays(Number(v))}
                  aria-label={t('staff.enquiries.trialDays')}
                  options={[1, 3, 7].map((d) => ({ value: d, label: t('staff.enquiries.days', { count: d }) }))}
                />
                <Button icon={<GiftOutlined />} loading={trial.isPending} onClick={() => trial.mutate()}>
                  {e.trialCode ? t('staff.enquiries.extendTrial') : t('staff.enquiries.startTrial')}
                </Button>
              </div>
            )}
            <Button icon={<EditOutlined />} onClick={() => navigate(`${base}/enquiries/${e.id}/edit`)}>
              {t('staff.enquiries.edit')}
            </Button>
            {open ? (
              <Button danger onClick={() => setLosing(true)}>
                {t('staff.enquiries.markLost')}
              </Button>
            ) : (
              <Button loading={status.isPending} onClick={() => status.mutate({ status: 'FOLLOW_UP' })}>
                {t('staff.enquiries.reopen')}
              </Button>
            )}
          </div>

          <section className="pp-section" aria-labelledby="pp-enq-notes">
            <h3 className="pp-section__title" id="pp-enq-notes">
              {t('staff.enquiries.notes')}
            </h3>
            {query.data?.notes?.length ? (
              <ol className="pp-enquiry-notes">
                {query.data.notes.map((n) => (
                  <li key={n.id}>
                    <p className="pp-enquiry-notes__text">{n.note}</p>
                    <p className="pp-staff-caption">{[n.createdByName, formatDay(n.createdAt)].filter(Boolean).join(' · ')}</p>
                  </li>
                ))}
              </ol>
            ) : (
              <p className="pp-muted">{t('staff.enquiries.noNotes')}</p>
            )}
            <Input.TextArea
              value={note}
              maxLength={500}
              autoSize={{ minRows: 2, maxRows: 5 }}
              placeholder={t('staff.enquiries.notePlaceholder')}
              aria-label={t('staff.enquiries.addNote')}
              onChange={(ev) => setNote(ev.target.value)}
            />
            <label className="pp-enquiry-notes__date">
              <span>{t('staff.enquiries.nextFollowUp')}</span>
              <input type="date" min={isoToday()} value={noteDate} onChange={(ev) => setNoteDate(ev.target.value)} className="ant-input" />
            </label>
            <Button disabled={!note.trim()} loading={addNote.isPending} onClick={() => addNote.mutate()}>
              {t('staff.enquiries.addNote')}
            </Button>
          </section>
        </div>
      )}
      <ReasonModal
        open={losing}
        title={t('staff.enquiries.lostTitle', { name: e?.name })}
        label={t('staff.enquiries.lostReason')}
        actionLabel={t('staff.enquiries.markLost')}
        minLength={2}
        maxLength={200}
        loading={status.isPending}
        onSubmit={(reason) => status.mutate({ status: 'LOST', lostReason: reason })}
        onCancel={() => setLosing(false)}
      />
    </ResponsiveSheet>
  );
};

/** The trial guest's check-ins, newest first (#6, D76). */
const TrialVisits = ({ enquiryId }: { enquiryId: number }) => {
  const { t } = useTranslation();
  const visits = useQuery({
    queryKey: ['staff', 'enquiries', enquiryId, 'trial-visits'],
    queryFn: () => http.get<Schemas['TrialVisitDto'][]>(`/manage/enquiries/${enquiryId}/trial-visits`),
  });
  if (!visits.data) return null;
  return (
    <section className="pp-trial-visits" aria-label={t('staff.enquiries.trialVisits')}>
      <h3 className="pp-trial-visits__title">{t('staff.enquiries.trialVisits')}</h3>
      {visits.data.length ? (
        <ul>
          {visits.data.map((v) => (
            <li key={v.checkInAt ?? v.date}>{formatDateTime(v.checkInAt)}</li>
          ))}
        </ul>
      ) : (
        <p className="pp-muted">{t('staff.enquiries.noTrialVisits')}</p>
      )}
    </section>
  );
};
