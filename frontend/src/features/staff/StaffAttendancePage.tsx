import { Suspense, useEffect, useMemo, useState } from 'react';
import { Outlet, useNavigate, useParams } from 'react-router-dom';
import { useForm, useWatch } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import dayjs from 'dayjs';
import { App, Button, DatePicker, Dropdown, Segmented } from 'antd';
import { DownOutlined, PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page, type Schemas } from '../../api/http';
import { EmptyState, PageHeader, PageSkeleton, Section, StatCard, StatGrid } from '../../components/ui/Page';
import { QueryError, useIsCompact } from '../../components/ui/data';
import { DownloadButton, ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { StatusTag } from '../../components/StatusTag';
import { Stagger } from '../../components/motion/motion';
import { FeatureGate } from '../../components/plans/features';
import { applyServerErrors, CheckboxField, NumberField, SegmentedField, SelectField, TextField } from '../../components/form/form';
import { useUrlState } from '../../hooks/useUrlState';
import { useAuthStore } from '../../store/authStore';
import { formatCurrency, formatDay, formatNumber, isoToday } from '../../utils/format';
import { useOwnerBranches, useStaff } from './api';
import { BranchScope } from './components';
import './staff.css';

export type StaffMember = Schemas['StaffMemberDto'];
type StaffDay = Schemas['StaffDayDto'];
type StaffMonth = Schemas['StaffMonthDto'];
type Payroll = Schemas['StaffPayrollDto'];
type PayrollRow = Schemas['StaffPayrollRow'];

export const STAFF_TYPES = ['BRANCH_ADMIN', 'TRAINER', 'RECEPTION', 'CLEANING', 'OTHER'] as const;
const DAY_STATUSES = ['PRESENT', 'HALF_DAY', 'PAID_LEAVE', 'UNPAID_LEAVE'] as const;
const TABS = ['today', 'payroll'] as const;

export const staffAttendanceKeys = {
  all: ['staff', 'staff-attendance'] as const,
  list: (branchId: string) => ['staff', 'staff-attendance', 'list', branchId] as const,
  month: (id: string, month: string) => ['staff', 'staff-attendance', 'month', id, month] as const,
  payroll: (month: string, branchId: string) => ['staff', 'staff-attendance', 'payroll', month, branchId] as const,
};

const useStaffMembers = (branchId = '') =>
  useQuery({ queryKey: staffAttendanceKeys.list(branchId), queryFn: () => http.get<StaffMember[]>('/manage/staff-members', { branchId }) });

const time = (iso?: string) => (iso ? dayjs(iso).format('HH:mm') : '');

/** Staff attendance (M7.9): today's check-in/out and leave; the Gym Owner also sees payroll. */
export const StaffAttendancePage = () => (
  <FeatureGate feature="STAFF_ATTENDANCE">
    <StaffAttendance />
  </FeatureGate>
);

const StaffAttendance = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const compact = useIsCompact();
  const navigate = useNavigate();
  const { values, set } = useUrlState(['tab', 'branchId'] as const);
  const tab = isOwner && values.tab === 'payroll' ? 'payroll' : 'today';
  const branchId = isOwner ? values.branchId : '';
  const add = isOwner ? (
    <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate('new')}>
      {t('staff.staffAttendance.add')}
    </Button>
  ) : null;

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.staffAttendance.title')} subtitle={t('staff.staffAttendance.subtitle')} actions={compact ? undefined : add} />
      {isOwner && (
        <div className="pp-scroll-x">
          <Segmented
            value={tab}
            onChange={(v) => set({ tab: v === 'today' ? null : String(v) })}
            options={TABS.map((k) => ({ value: k, label: t(`staff.staffAttendance.tabs.${k}`) }))}
          />
        </div>
      )}
      <BranchScope />
      {tab === 'today' ? <TodayList branchId={branchId} /> : <PayrollView branchId={branchId} />}
      {compact && add && <StickyActionBar>{add}</StickyActionBar>}
      <Suspense fallback={null}>
        <Outlet />
      </Suspense>
    </div>
  );
};

const TodayList = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const navigate = useNavigate();
  const { message } = App.useApp();
  const client = useQueryClient();
  const me = useAuthStore((s) => s.user?.id);
  const query = useStaffMembers(branchId);
  const today = isoToday();
  const act = useMutation({
    mutationFn: ({ id, action, status }: { id: number; action: 'check-in' | 'check-out' | 'day'; status?: string }) =>
      action === 'day'
        ? http.put<StaffDay>(`/manage/staff-members/${id}/days/${today}`, { status })
        : http.post<StaffDay>(`/manage/staff-members/${id}/${action}`),
    onSuccess: (day) => {
      void message.success(t(`staff.staffAttendance.done.${day.status}`, { time: time(day.checkOut ?? day.checkIn) }), 2.5);
      void client.invalidateQueries({ queryKey: staffAttendanceKeys.all });
    },
    onError: (error) => void message.error((error as { message?: string }).message ?? t('errors.generic'), 4),
  });

  if (query.isLoading) return <PageSkeleton variant="list" />;
  if (query.error) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  const rows = (query.data ?? []).filter((s) => s.active);
  if (!rows.length)
    return (
      <EmptyState
        title={t('staff.staffAttendance.empty')}
        description={isOwner ? t('staff.staffAttendance.emptyOwner') : t('staff.staffAttendance.emptyAdmin')}
      />
    );
  return (
    <Stagger as="ul" className="pp-card-list__items">
      {rows.map((s) => {
        const own = !isOwner && s.userId != null && s.userId === me;
        const busy = act.isPending && act.variables?.id === s.id;
        const line = s.todayStatus
          ? [s.todayCheckIn && t('staff.staffAttendance.in', { time: time(s.todayCheckIn) }), s.todayCheckOut && t('staff.staffAttendance.out', { time: time(s.todayCheckOut) })]
              .filter(Boolean)
              .join(' · ')
          : t('staff.staffAttendance.notMarked');
        return (
          <article key={s.id} className="pp-list-card pp-staff-attendance-card">
            <button type="button" className="pp-list-card__body pp-pressable pp-plain-button" onClick={() => navigate(String(s.id))}>
              <span className="pp-list-card__top">
                <span className="pp-list-card__title">{s.name}</span>
                {s.todayStatus && <StatusTag status={`STAFF_${s.todayStatus}`} />}
              </span>
              <span className="pp-list-card__meta">
                {[t(`staff.staffAttendance.types.${s.staffType}`), isOwner ? s.branchName : null].filter(Boolean).join(' · ')}
              </span>
              <span className="pp-list-card__key">{line}</span>
            </button>
            {!own && (
              <div className="pp-list-card__actions pp-staff-day-actions">
                {!s.todayStatus && (
                  <Button type="primary" loading={busy} onClick={() => act.mutate({ id: s.id!, action: 'check-in' })}>
                    {t('staff.staffAttendance.checkIn')}
                  </Button>
                )}
                {s.todayStatus === 'PRESENT' && s.todayCheckIn && !s.todayCheckOut && (
                  <Button loading={busy} onClick={() => act.mutate({ id: s.id!, action: 'check-out' })}>
                    {t('staff.staffAttendance.checkOut')}
                  </Button>
                )}
                {!s.todayStatus && (
                  <Dropdown
                    trigger={['click']}
                    menu={{
                      items: DAY_STATUSES.filter((k) => k !== 'PRESENT').map((k) => ({ key: k, label: t(`statusNames.STAFF_${k}`) })),
                      onClick: ({ key }) => act.mutate({ id: s.id!, action: 'day', status: key }),
                    }}
                  >
                    <Button aria-label={t('staff.staffAttendance.markOther', { name: s.name })}>
                      {t('staff.staffAttendance.mark')} <DownOutlined />
                    </Button>
                  </Dropdown>
                )}
              </div>
            )}
          </article>
        );
      })}
    </Stagger>
  );
};

const MonthPicker = ({ id, month, onChange }: { id: string; month: string; onChange: (month: string) => void }) => {
  const { t } = useTranslation();
  return (
    <div className="pp-field pp-month-field">
      <label className="pp-field__label" htmlFor={id}>
        {t('staff.staffAttendance.month')}
      </label>
      <DatePicker
        id={id}
        picker="month"
        value={dayjs(`${month}-01`)}
        allowClear={false}
        inputReadOnly
        maxDate={dayjs()}
        format="MMM YYYY"
        onChange={(v) => v && onChange(v.format('YYYY-MM'))}
      />
    </div>
  );
};

const PayrollView = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const [month, setMonth] = useState(dayjs().format('YYYY-MM'));
  const query = useQuery({
    queryKey: staffAttendanceKeys.payroll(month, branchId),
    queryFn: () => http.get<Payroll>('/owner/staff-payroll', { month, branchId }),
  });
  const p = query.data;
  const params = new URLSearchParams({ month, ...(branchId ? { branchId } : {}) });
  return (
    <>
      <MonthPicker id="pp-payroll-month" month={month} onChange={setMonth} />
      {query.isLoading ? (
        <PageSkeleton variant="dashboard" />
      ) : query.error || !p ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <>
          <StatGrid>
            <StatCard label={t('staff.staffAttendance.staffCount')} value={formatNumber(p.staff?.length ?? 0)} />
            <StatCard label={t('staff.staffAttendance.totalSalary')} value={formatCurrency(p.totalSalary)} />
            <StatCard label={t('staff.staffAttendance.totalDue')} value={formatCurrency(p.totalDue)} />
          </StatGrid>
          <Section title={t('staff.staffAttendance.byStaff')} id="pp-payroll-rows">
            {!p.staff?.length ? (
              <p className="pp-muted">{t('staff.staffAttendance.empty')}</p>
            ) : (
              <ul className="pp-staff-list">
                {p.staff.map((r) => (
                  <PayrollCard key={r.staffId} row={r} />
                ))}
              </ul>
            )}
          </Section>
          <p className="pp-field__hint">{t('staff.staffAttendance.rule')}</p>
          <DownloadButton
            url={`/owner/staff-payroll/export?${params.toString()}`}
            fileName={`pulseport-staff-payroll-${month}.xlsx`}
            label={t('staff.staffAttendance.download')}
          />
        </>
      )}
    </>
  );
};

const PayrollCard = ({ row: r }: { row: PayrollRow }) => {
  const { t } = useTranslation();
  return (
    <li className="pp-surface pp-staff-card">
      <div className="pp-staff-card__top">
        <span className="pp-staff-card__title">{r.name}</span>
        <span className="pp-stat">{r.salaryDue == null ? '' : formatCurrency(r.salaryDue)}</span>
      </div>
      <p className="pp-staff-card__meta">
        {t('staff.staffAttendance.payrollLine', {
          present: r.present,
          half: r.halfDays,
          leave: r.paidLeave,
          unpaid: r.unpaidLeave,
          offs: r.weeklyOffs,
          payable: formatNumber(r.payableDays),
        })}
      </p>
      <p className="pp-staff-card__meta">
        {[
          r.monthlySalary == null ? null : t('staff.staffAttendance.salaryOf', { amount: formatCurrency(r.monthlySalary) }),
          Number(r.hours) > 0 ? t('staff.staffAttendance.hours', { value: formatNumber(r.hours) }) : null,
          r.unmarked ? t('staff.staffAttendance.unmarked', { count: r.unmarked }) : null,
        ]
          .filter(Boolean)
          .join(' · ')}
      </p>
    </li>
  );
};

const memberSchema = (needBranch: boolean) =>
  z
    .object({
      staffType: z.enum(STAFF_TYPES),
      branchId: z.string().nullable().optional(),
      link: z.string().nullable().optional(),
      name: z.string().trim().min(1).max(100),
      phone: z.union([z.literal(''), z.string().regex(/^[6-9]\d{9}$/)]).optional(),
      monthlySalary: z.number().min(0),
      weeklyOff: z.string(),
      active: z.boolean(),
    })
    .refine((v) => !needBranch || !!v.branchId, { path: ['branchId'] });
type MemberForm = z.infer<ReturnType<typeof memberSchema>>;

/** staff-attendance/new and staff-attendance/:id/edit (Gym Owner). */
export const StaffMemberSheet = () => {
  const { t } = useTranslation();
  const { id } = useParams();
  const isNew = !id;
  const { base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const branches = useOwnerBranches(isNew);
  const list = useStaffMembers();
  const existing = list.data?.find((s) => String(s.id) === id);
  const close = () => navigate(isNew ? `${base}/staff-attendance` : `${base}/staff-attendance/${id}`);
  const schema = useMemo(() => memberSchema(isNew), [isNew]);
  const { control, handleSubmit, setError, setValue, reset, formState } = useForm<MemberForm>({
    resolver: zodResolver(schema),
    defaultValues: { staffType: 'RECEPTION', branchId: null, link: null, name: '', phone: '', monthlySalary: 0, weeklyOff: '', active: true },
  });
  const type = useWatch({ control, name: 'staffType' });
  const formBranch = useWatch({ control, name: 'branchId' });
  const branchId = isNew ? formBranch : existing ? String(existing.branchId) : null;
  const admins = useQuery({
    queryKey: ['owner', 'branch-admins', 'staff-link', branchId],
    queryFn: () => http.get<Page<Schemas['BranchAdminDto']>>('/owner/branch-admins', { branchId, size: 100 }),
    enabled: type === 'BRANCH_ADMIN' && !!branchId,
  });
  const trainers = useQuery({
    queryKey: ['staff', 'training', 'trainers', 'staff-link', branchId],
    queryFn: () => http.get<Schemas['TrainerDto'][]>('/manage/trainers', { branchId }),
    enabled: type === 'TRAINER' && !!branchId,
    retry: false,
  });
  const linkOptions =
    type === 'BRANCH_ADMIN'
      ? (admins.data?.items ?? []).map((a) => ({ value: String(a.id), label: a.fullName ?? '', name: a.fullName, phone: a.phone }))
      : type === 'TRAINER'
        ? (trainers.data ?? []).map((tr) => ({ value: String(tr.id), label: tr.name ?? '', name: tr.name, phone: tr.phone }))
        : [];
  // Picking a branch admin or trainer fills in their name and phone
  const link = useWatch({ control, name: 'link' });
  const picked = linkOptions.find((o) => o.value === link);
  useEffect(() => {
    if (!picked || String(existing?.userId ?? existing?.trainerId ?? '') === link) return;
    if (picked.name) setValue('name', picked.name, { shouldDirty: true });
    if (picked.phone) setValue('phone', picked.phone, { shouldDirty: true });
  }, [picked?.value]);
  useEffect(() => {
    if (existing)
      reset({
        staffType: (existing.staffType ?? 'OTHER') as MemberForm['staffType'],
        branchId: String(existing.branchId),
        link: existing.userId != null ? String(existing.userId) : existing.trainerId != null ? String(existing.trainerId) : null,
        name: existing.name ?? '',
        phone: existing.phone ?? '',
        monthlySalary: existing.monthlySalary ?? 0,
        weeklyOff: existing.weeklyOff ? String(existing.weeklyOff) : '',
        active: !!existing.active,
      });
  }, [existing, reset]);
  const save = useMutation({
    mutationFn: (v: MemberForm) => {
      const link = v.link ? Number(v.link) : undefined;
      const body = {
        staffType: v.staffType,
        userId: v.staffType === 'BRANCH_ADMIN' ? link : undefined,
        trainerId: v.staffType === 'TRAINER' ? link : undefined,
        name: v.name.trim(),
        phone: v.phone || undefined,
        monthlySalary: v.monthlySalary,
        weeklyOff: v.weeklyOff ? Number(v.weeklyOff) : undefined,
        active: v.active,
      };
      return isNew
        ? http.post<StaffMember>('/owner/staff-members', { ...body, branchId: v.branchId ? Number(v.branchId) : undefined })
        : http.put<StaffMember>(`/owner/staff-members/${id}`, body);
    },
    onSuccess: () => {
      void message.success(t('staff.staffAttendance.saved'), 2.5);
      void client.invalidateQueries({ queryKey: staffAttendanceKeys.all });
    },
    onError: (error) => applyServerErrors(error, setError),
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);
  const submit = handleSubmit((v) => save.mutate(v));
  const weekdays = [1, 2, 3, 4, 5, 6, 7].map((d) => ({ value: String(d), label: t(`staff.staffAttendance.weekdays.${d}`) }));
  return (
    <ResponsiveSheet
      title={isNew ? t('staff.staffAttendance.add') : t('staff.staffAttendance.edit')}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
          {t('staff.staffAttendance.save')}
        </Button>
      }
    >
      <form className="pp-form-stack" onSubmit={submit} noValidate>
        {isNew && (
          <SelectField
            control={control}
            name="branchId"
            label={t('owner.common.branch')}
            placeholder={t('owner.common.chooseBranch')}
            options={(branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE').map((b) => ({ value: String(b.id), label: b.name ?? '' }))}
          />
        )}
        <SelectField
          control={control}
          name="staffType"
          label={t('staff.staffAttendance.type')}
          options={STAFF_TYPES.map((k) => ({ value: k, label: t(`staff.staffAttendance.types.${k}`) }))}
        />
        {(type === 'BRANCH_ADMIN' || type === 'TRAINER') && (
          <SelectField
            control={control}
            name="link"
            label={type === 'BRANCH_ADMIN' ? t('staff.staffAttendance.linkAdmin') : t('staff.staffAttendance.linkTrainer')}
            required={false}
            allowClear
            placeholder={branchId ? t('staff.staffAttendance.linkPlaceholder') : t('owner.common.chooseBranch')}
            loading={admins.isLoading || trainers.isLoading}
            options={linkOptions.map(({ value, label }) => ({ value, label }))}
            hint={t('staff.staffAttendance.linkHint')}
          />
        )}
        <TextField control={control} name="name" label={t('staff.staffAttendance.name')} maxLength={100} autoComplete="off" />
        <TextField control={control} name="phone" label={t('staff.staffAttendance.phone')} required={false} inputMode="tel" maxLength={10} addonBefore="+91" />
        <NumberField control={control} name="monthlySalary" label={t('staff.staffAttendance.salary')} min={0} decimal prefix="₹" />
        <SelectField
          control={control}
          name="weeklyOff"
          label={t('staff.staffAttendance.weeklyOff')}
          required={false}
          options={[{ value: '', label: t('staff.staffAttendance.noWeeklyOff') }, ...weekdays]}
          hint={t('staff.staffAttendance.weeklyOffHint')}
        />
        <CheckboxField control={control} name="active" label={t('staff.staffAttendance.activeLabel')} />
      </form>
    </ResponsiveSheet>
  );
};

const daySchema = z
  .object({
    status: z.enum(DAY_STATUSES),
    checkIn: z.string().optional(),
    checkOut: z.string().optional(),
    note: z.string().max(200).optional(),
  })
  .refine((v) => !v.checkOut || !!v.checkIn, { path: ['checkIn'] })
  .refine((v) => !v.checkOut || !v.checkIn || v.checkOut >= v.checkIn, { path: ['checkOut'] });
type DayForm = z.infer<typeof daySchema>;

/** staff-attendance/:id: the staff member's month, each day editable. */
export const StaffDaysSheet = () => {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const { isOwner, base } = useStaff();
  const navigate = useNavigate();
  const me = useAuthStore((s) => s.user?.id);
  const [month, setMonth] = useState(dayjs().format('YYYY-MM'));
  const [editing, setEditing] = useState<string | null>(null);
  const query = useQuery({
    queryKey: staffAttendanceKeys.month(id, month),
    queryFn: () => http.get<StaffMonth>(`/manage/staff-members/${id}/days`, { month }),
  });
  const close = () => navigate(`${base}/staff-attendance`);
  const m = query.data;
  const staff = m?.staff;
  const own = !isOwner && staff?.userId != null && staff.userId === me;
  const today = isoToday();
  const editableFrom = dayjs().subtract(1, 'month').startOf('month').format('YYYY-MM-DD');
  const days = useMemo(() => {
    const first = dayjs(`${month}-01`);
    const last = first.endOf('month').format('YYYY-MM-DD') < today ? first.endOf('month') : dayjs(today);
    const out: string[] = [];
    for (let d = last; !d.isBefore(first, 'day'); d = d.subtract(1, 'day')) out.push(d.format('YYYY-MM-DD'));
    return out;
  }, [month, today]);
  const byDate = new Map((m?.days ?? []).map((d) => [d.date, d]));
  return (
    <ResponsiveSheet
      title={staff?.name ?? t('staff.staffAttendance.title')}
      onClose={close}
      footer={
        isOwner ? (
          <Button size="large" onClick={() => navigate('edit')}>
            {t('staff.staffAttendance.edit')}
          </Button>
        ) : undefined
      }
    >
      <MonthPicker id="pp-staff-days-month" month={month} onChange={setMonth} />
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error || !m ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <>
          <p className="pp-staff-card__meta">
            {t('staff.staffAttendance.payrollLine', {
              present: m.summary?.present,
              half: m.summary?.halfDays,
              leave: m.summary?.paidLeave,
              unpaid: m.summary?.unpaidLeave,
              offs: m.summary?.weeklyOffs,
              payable: formatNumber(m.summary?.payableDays),
            })}
            {m.summary?.salaryDue != null && ` · ${t('staff.staffAttendance.due', { amount: formatCurrency(m.summary.salaryDue) })}`}
          </p>
          <ul className="pp-staff-days">
            {days.map((date) => {
              const day = byDate.get(date);
              const isoDay = dayjs(date).day() || 7;
              const isOff = !day && staff?.weeklyOff === isoDay;
              const canEdit = !own && !!staff?.active && date >= editableFrom;
              return (
                <li key={date} className="pp-staff-day">
                  <div className="pp-staff-day__row">
                    <span className="pp-staff-day__date">{formatDay(date)}</span>
                    {day ? (
                      <StatusTag status={`STAFF_${day.status}`} />
                    ) : (
                      <span className="pp-muted">{isOff ? t('staff.staffAttendance.weeklyOffDay') : t('staff.staffAttendance.notMarked')}</span>
                    )}
                    {canEdit && editing !== date && (
                      <Button type="link" size="small" onClick={() => setEditing(date)} aria-label={t('staff.staffAttendance.editDay', { date: formatDay(date) })}>
                        {t('staff.staffAttendance.change')}
                      </Button>
                    )}
                  </div>
                  {day && (day.checkIn || day.note) && (
                    <p className="pp-staff-card__meta">
                      {[
                        day.checkIn && t('staff.staffAttendance.in', { time: time(day.checkIn) }),
                        day.checkOut && t('staff.staffAttendance.out', { time: time(day.checkOut) }),
                        day.hours && t('staff.staffAttendance.hours', { value: formatNumber(day.hours) }),
                        day.note,
                      ]
                        .filter(Boolean)
                        .join(' · ')}
                    </p>
                  )}
                  {editing === date && <DayEditor staffId={id} date={date} day={day} onDone={() => setEditing(null)} />}
                </li>
              );
            })}
          </ul>
        </>
      )}
    </ResponsiveSheet>
  );
};

const DayEditor = ({ staffId, date, day, onDone }: { staffId: string; date: string; day?: StaffDay; onDone: () => void }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const { control, handleSubmit, setError } = useForm<DayForm>({
    resolver: zodResolver(daySchema),
    defaultValues: {
      status: (day?.status ?? 'PRESENT') as DayForm['status'],
      checkIn: time(day?.checkIn),
      checkOut: time(day?.checkOut),
      note: day?.note ?? '',
    },
  });
  const status = useWatch({ control, name: 'status' });
  const timed = status === 'PRESENT' || status === 'HALF_DAY';
  const done = () => {
    void client.invalidateQueries({ queryKey: staffAttendanceKeys.all });
    onDone();
  };
  const save = useMutation({
    mutationFn: (v: DayForm) =>
      http.put<StaffDay>(`/manage/staff-members/${staffId}/days/${date}`, {
        status: v.status,
        checkIn: timed && v.checkIn ? v.checkIn : undefined,
        checkOut: timed && v.checkOut ? v.checkOut : undefined,
        note: v.note?.trim() || undefined,
      }),
    onSuccess: () => {
      void message.success(t('staff.staffAttendance.daySaved'), 2.5);
      done();
    },
    onError: (error) => applyServerErrors(error, setError),
  });
  const clear = useMutation({
    mutationFn: () => http.delete<void>(`/manage/staff-members/${staffId}/days/${date}`),
    onSuccess: done,
  });
  const submit = handleSubmit((v) => save.mutate(v));
  return (
    <form className="pp-form-stack pp-staff-day__editor" onSubmit={submit} noValidate>
      <SegmentedField
        control={control}
        name="status"
        label={t('staff.staffAttendance.status')}
        options={DAY_STATUSES.map((k) => ({ value: k, label: t(`staff.staffAttendance.short.${k}`) }))}
      />
      {timed && (
        <div className="pp-staff-day__times">
          <TextField control={control} name="checkIn" label={t('staff.staffAttendance.checkInTime')} required={false} type="time" />
          <TextField control={control} name="checkOut" label={t('staff.staffAttendance.checkOutTime')} required={false} type="time" />
        </div>
      )}
      <TextField control={control} name="note" label={t('staff.staffAttendance.note')} required={false} maxLength={200} />
      <div className="pp-staff-day-actions">
        <Button type="primary" htmlType="submit" loading={save.isPending}>
          {t('staff.staffAttendance.saveDay')}
        </Button>
        {day && (
          <Button danger loading={clear.isPending} onClick={() => clear.mutate()}>
            {t('staff.staffAttendance.clearDay')}
          </Button>
        )}
        <Button onClick={onDone}>{t('staff.staffAttendance.cancel')}</Button>
      </div>
    </form>
  );
};
