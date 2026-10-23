import { Suspense, useEffect, useMemo } from 'react';
import { Outlet, useNavigate, useParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { App, Button, Segmented } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { EmptyState, PageHeader, PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError, useIsCompact } from '../../components/ui/data';
import { ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { StatusTag } from '../../components/StatusTag';
import { FeatureGate } from '../../components/plans/features';
import { applyServerErrors, CheckboxField, NumberField, SelectField, TextField } from '../../components/form/form';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDay } from '../../utils/format';
import { useOwnerBranches, useStaff } from './api';
import { BranchScope } from './components';
import { useTrainers } from './TrainingPage';
import './staff.css';

export type GymClass = Schemas['GymClassDto'];
export type Occurrence = Schemas['ClassOccurrenceDto'];
type Roster = Schemas['ClassRosterDto'];

const DAYS = [1, 2, 3, 4, 5, 6, 7] as const;
const classKeys = {
  week: (branchId: string) => ['staff', 'classes', 'week', branchId] as const,
  list: (branchId: string) => ['staff', 'classes', 'list', branchId] as const,
  roster: (id: string, date: string) => ['staff', 'classes', 'roster', id, date] as const,
};

/** "18:30" from "18:30:00". */
export const hhmm = (time?: string) => (time ?? '').slice(0, 5);

/** Groups occurrences by date, keeping order. */
export const byDate = (rows: Occurrence[]) =>
  rows.reduce<{ date: string; items: Occurrence[] }[]>((groups, o) => {
    const last = groups[groups.length - 1];
    if (last?.date === o.date) last.items.push(o);
    else groups.push({ date: o.date ?? '', items: [o] });
    return groups;
  }, []);

/** Classes (M7.6): this week's classes with bookings, and the weekly schedule. */
export const ClassesPage = () => (
  <FeatureGate feature="CLASSES">
    <Classes />
  </FeatureGate>
);

const Classes = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const compact = useIsCompact();
  const navigate = useNavigate();
  const { values, set } = useUrlState(['tab', 'branchId'] as const);
  const tab = values.tab === 'schedule' ? 'schedule' : 'week';
  const branchId = isOwner ? values.branchId : '';
  const add = (
    <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate('new')}>
      {t('staff.classes.add')}
    </Button>
  );
  return (
    <div className="pp-page">
      <PageHeader title={t('staff.classes.title')} subtitle={t('staff.classes.subtitle')} actions={compact ? undefined : add} />
      <div className="pp-scroll-x">
        <Segmented
          value={tab}
          onChange={(v) => set({ tab: v === 'week' ? null : String(v) })}
          options={[
            { value: 'week', label: t('staff.classes.thisWeek') },
            { value: 'schedule', label: t('staff.classes.schedule') },
          ]}
        />
      </div>
      <BranchScope />
      {tab === 'week' ? <Week branchId={branchId} /> : <Schedule branchId={branchId} />}
      {compact && <StickyActionBar>{add}</StickyActionBar>}
      <Suspense fallback={null}>
        <Outlet />
      </Suspense>
    </div>
  );
};

const Week = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const navigate = useNavigate();
  const query = useQuery({ queryKey: classKeys.week(branchId), queryFn: () => http.get<Occurrence[]>('/manage/classes/week', { branchId }) });
  if (query.isLoading) return <PageSkeleton variant="list" />;
  if (query.error) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  if (!query.data?.length) return <EmptyState title={t('staff.classes.empty')} description={t('staff.classes.emptyHint')} />;
  return (
    <>
      {byDate(query.data).map((g) => (
        <Section key={g.date} title={formatDay(g.date)} id={`pp-classes-${g.date}`}>
          <ul className="pp-card-list__items">
            {g.items.map((o) => (
              <li key={`${o.classId}-${o.date}`} className="pp-list-card">
                <button type="button" className="pp-list-card__body pp-pressable pp-plain-button" onClick={() => navigate(`roster/${o.classId}/${o.date}`)}>
                  <span className="pp-list-card__top">
                    <span className="pp-list-card__title">
                      <span className="pp-class-time pp-stat">{hhmm(o.startTime)}</span> {o.name}
                    </span>
                    <span className={`pp-class-count${(o.booked ?? 0) >= (o.capacity ?? 0) ? ' pp-class-count--full' : ''}`}>
                      {t('staff.classes.count', { booked: o.booked, capacity: o.capacity })}
                    </span>
                  </span>
                  <span className="pp-list-card__meta">
                    {[o.trainerName, isOwner ? o.branchName : null, t('staff.classes.minutes', { count: o.durationMinutes }), o.waitlisted ? t('staff.classes.waiting', { count: o.waitlisted }) : null]
                      .filter(Boolean)
                      .join(' · ')}
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </Section>
      ))}
    </>
  );
};

const Schedule = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const navigate = useNavigate();
  const query = useQuery({ queryKey: classKeys.list(branchId), queryFn: () => http.get<GymClass[]>('/manage/classes', { branchId }) });
  if (query.isLoading) return <PageSkeleton variant="list" />;
  if (query.error) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  if (!query.data?.length) return <EmptyState title={t('staff.classes.empty')} description={t('staff.classes.emptyHint')} />;
  return (
    <ul className="pp-card-list__items">
      {query.data.map((c) => (
        <li key={c.id} className="pp-list-card">
          <button type="button" className="pp-list-card__body pp-pressable pp-plain-button" onClick={() => navigate(`edit/${c.id}`)}>
            <span className="pp-list-card__top">
              <span className="pp-list-card__title">{c.name}</span>
              <StatusTag status={c.active ? 'ACTIVE' : 'INACTIVE'} />
            </span>
            <span className="pp-list-card__meta">
              {[t(`staff.classes.day.${c.dayOfWeek}`), hhmm(c.startTime), t('staff.classes.minutes', { count: c.durationMinutes }), c.trainerName, isOwner ? c.branchName : null]
                .filter(Boolean)
                .join(' · ')}
            </span>
            <span className="pp-list-card__key">{t('staff.classes.capacity', { count: c.capacity })}</span>
          </button>
        </li>
      ))}
    </ul>
  );
};

/** classes/roster/:id/:date: who booked and the waitlist; mark attended or no-show once started. */
export const RosterSheet = () => {
  const { t } = useTranslation();
  const { id = '', date = '' } = useParams();
  const { base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const query = useQuery({ queryKey: classKeys.roster(id, date), queryFn: () => http.get<Roster>(`/manage/classes/${id}/roster`, { date }) });
  const mark = useMutation({
    mutationFn: ({ bookingId, status }: { bookingId: number; status: string }) => http.patch(`/manage/class-bookings/${bookingId}`, { status }),
    onSuccess: () => void client.invalidateQueries({ queryKey: ['staff', 'classes'] }),
    onError: (error) => void message.error(applyServerErrors(error, () => undefined, { toastOther: false }).message ?? t('errors.generic'), 5),
  });
  const o = query.data?.occurrence;
  return (
    <ResponsiveSheet title={o ? `${o.name} · ${formatDay(o.date)} ${hhmm(o.startTime)}` : t('staff.classes.title')} onClose={() => navigate(`${base}/classes`)}>
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error || !query.data ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : !query.data.bookings?.length ? (
        <p className="pp-muted">{t('staff.classes.noBookings')}</p>
      ) : (
        <ul className="pp-staff-list">
          {query.data.bookings.map((b) => (
            <li key={b.id} className="pp-surface pp-staff-card">
              <div className="pp-staff-card__top">
                <span className="pp-staff-card__title">{b.memberName}</span>
                <StatusTag status={`CLASS_${b.status}`} />
              </div>
              <p className="pp-staff-card__meta">
                {[b.memberCode, b.status === 'WAITLISTED' ? t('staff.classes.position', { n: b.waitlistPosition }) : null].filter(Boolean).join(' · ')}
              </p>
              {b.status !== 'WAITLISTED' && (
                <div className="pp-staff-card__actions">
                  <Button
                    type={b.status === 'ATTENDED' ? 'primary' : 'default'}
                    onClick={() => mark.mutate({ bookingId: b.id!, status: b.status === 'ATTENDED' ? 'BOOKED' : 'ATTENDED' })}
                  >
                    {t('staff.classes.attended')}
                  </Button>
                  <Button danger={b.status === 'NO_SHOW'} onClick={() => mark.mutate({ bookingId: b.id!, status: b.status === 'NO_SHOW' ? 'BOOKED' : 'NO_SHOW' })}>
                    {t('staff.classes.noShow')}
                  </Button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </ResponsiveSheet>
  );
};

const schema = (needBranch: boolean) =>
  z
    .object({
      name: z.string().trim().min(1).max(80),
      dayOfWeek: z.number().int().min(1).max(7),
      startTime: z.string().regex(/^\d{2}:\d{2}$/),
      durationMinutes: z.number().int().min(15).max(240),
      capacity: z.number().int().min(1).max(200),
      trainerId: z.number().nullable().optional(),
      active: z.boolean(),
      branchId: z.string().nullable().optional(),
    })
    .refine((v) => !needBranch || !!v.branchId, { path: ['branchId'] });
type ClassForm = z.infer<ReturnType<typeof schema>>;

/** classes/new and classes/edit/:id. */
export const ClassSheet = () => {
  const { t } = useTranslation();
  const { id } = useParams();
  const isNew = !id;
  const { isOwner, base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const branches = useOwnerBranches(isOwner && isNew);
  const trainers = useTrainers();
  const list = useQuery({ queryKey: classKeys.list(''), queryFn: () => http.get<GymClass[]>('/manage/classes'), enabled: !isNew });
  const existing = list.data?.find((c) => String(c.id) === id);
  const close = () => navigate(`${base}/classes${isNew ? '' : '?tab=schedule'}`);
  const resolver = useMemo(() => zodResolver(schema(isOwner && isNew)), [isOwner, isNew]);
  const { control, handleSubmit, setError, reset, formState } = useForm<ClassForm>({
    resolver,
    defaultValues: { name: '', dayOfWeek: 1, startTime: '18:00', durationMinutes: 60, capacity: 20, trainerId: null, active: true, branchId: null },
  });
  useEffect(() => {
    if (existing)
      reset({ name: existing.name ?? '', dayOfWeek: existing.dayOfWeek ?? 1, startTime: hhmm(existing.startTime), durationMinutes: existing.durationMinutes ?? 60, capacity: existing.capacity ?? 20, trainerId: existing.trainerId ?? null, active: !!existing.active });
  }, [existing, reset]);
  const save = useMutation({
    mutationFn: (v: ClassForm) => {
      const body = { ...v, branchId: undefined, trainerId: v.trainerId ?? undefined };
      return isNew
        ? http.post<GymClass>('/manage/classes', { ...body, branchId: v.branchId ? Number(v.branchId) : undefined })
        : http.put<GymClass>(`/manage/classes/${id}`, body);
    },
    onSuccess: () => {
      void message.success(t('staff.classes.saved'), 2.5);
      void client.invalidateQueries({ queryKey: ['staff', 'classes'] });
    },
    onError: (error) => applyServerErrors(error, setError),
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);
  const submit = handleSubmit((v) => save.mutate(v));
  return (
    <ResponsiveSheet
      title={isNew ? t('staff.classes.add') : t('staff.classes.edit')}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
          {t('staff.classes.save')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={submit} noValidate>
        <TextField control={control} name="name" label={t('staff.classes.name')} maxLength={80} hint={t('staff.classes.nameHint')} />
        {isOwner && isNew && (
          <SelectField
            control={control}
            name="branchId"
            label={t('owner.common.branch')}
            placeholder={t('owner.common.chooseBranch')}
            options={(branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE').map((b) => ({ value: String(b.id), label: b.name ?? '' }))}
          />
        )}
        <SelectField control={control} name="dayOfWeek" label={t('staff.classes.dayLabel')} options={DAYS.map((d) => ({ value: d, label: t(`staff.classes.day.${d}`) }))} />
        <TextField control={control} name="startTime" label={t('staff.classes.start')} type="time" />
        <NumberField control={control} name="durationMinutes" label={t('staff.classes.duration')} min={15} max={240} step={5} />
        <NumberField control={control} name="capacity" label={t('staff.classes.capacityLabel')} min={1} max={200} step={1} />
        <SelectField
          control={control}
          name="trainerId"
          label={t('staff.classes.trainer')}
          required={false}
          allowClear
          placeholder={t('staff.training.chooseTrainer')}
          options={(trainers.data ?? []).filter((tr) => tr.active).map((tr) => ({ value: tr.id!, label: tr.name ?? '' }))}
        />
        <CheckboxField control={control} name="active" label={t('staff.classes.active')} />
      </form>
    </ResponsiveSheet>
  );
};
