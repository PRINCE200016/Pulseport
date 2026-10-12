import { useEffect, useId, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { App, AutoComplete, Button, DatePicker, Input, Segmented, Select, type InputRef } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import dayjs from 'dayjs';
import { useTranslation } from 'react-i18next';
import i18n from '../../i18n/i18n';
import { http, type Page } from '../../api/http';
import { toApiError } from '../../api/errors';
import { EmptyState, PageHeader, PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { useUrlState } from '../../hooks/useUrlState';
import { useDebouncedValue } from '../../hooks/useDebouncedValue';
import { formatDay, formatNumber, isoToday } from '../../utils/format';
import { staffKeys, useOwnerBranches, useStaff, type MemberListItem, type Visit } from './api';
import './staff.css';

const TABS = ['desk', 'history'] as const;

const formatTime = (iso?: string) =>
  iso ? new Intl.DateTimeFormat(i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN', { hour: 'numeric', minute: '2-digit' }).format(new Date(iso)) : '-';

/**
 * Front-desk check-in by member code (Design.md 7.3 AttendanceDesk, 13.2.14), only for branches
 * with attendance switched on. The owner works at one attendance branch at a time (?branchId=); a
 * Branch Admin learns that attendance is off from the 403 on the visit list (no branch endpoint, G4).
 */
export const AttendancePage = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const { values, set } = useUrlState(['tab', 'date', 'branchId'] as const);
  const tab = values.tab === 'history' ? 'history' : 'desk';
  const branches = useOwnerBranches(isOwner);
  const enabled = (branches.data?.items ?? []).filter((b) => b.attendanceEnabled && b.status === 'ACTIVE');
  const branchId = isOwner ? (enabled.find((b) => String(b.id) === values.branchId) ?? enabled[0])?.id : undefined;
  const branchSelectId = useId();

  const header = <PageHeader title={t('staff.attendance.title')} />;
  if (isOwner && branches.isLoading) return <div className="pp-page">{header}<PageSkeleton variant="list" /></div>;
  if (isOwner && branches.error) return <div className="pp-page">{header}<QueryError error={branches.error} onRetry={() => void branches.refetch()} /></div>;
  if (isOwner && !enabled.length) return <div className="pp-page">{header}<AttendanceOff /></div>;

  return (
    <div className="pp-page">
      {header}
      {isOwner && (
        <div className="pp-branch-scope">
          <label htmlFor={branchSelectId} className="pp-visually-hidden">
            {t('staff.scope.label')}
          </label>
          <Select
            id={branchSelectId}
            className="pp-branch-scope__select"
            value={String(branchId)}
            onChange={(v: string) => set({ branchId: v })}
            options={enabled.map((b) => ({ value: String(b.id), label: b.name }))}
            popupMatchSelectWidth={false}
          />
        </div>
      )}
      <div className="pp-staff-tabs">
        <Segmented
          value={tab}
          onChange={(v) => set({ tab: v === 'desk' ? null : String(v), date: null })}
          options={TABS.map((key) => ({ value: key, label: t(`staff.attendance.tabs.${key}`) }))}
        />
      </div>
      {tab === 'desk' ? <Desk branchId={branchId} /> : <History branchId={branchId} date={values.date} onDate={(date) => set({ date })} />}
    </div>
  );
};

const AttendanceOff = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  return (
    <EmptyState
      title={t('staff.attendance.offTitle')}
      description={isOwner ? t('staff.attendance.offOwner') : t('staff.attendance.offBranch')}
      action={
        isOwner && (
          <Link className="pp-button-link pp-pressable" to="/owner/branches">
            {t('staff.common.openBranches')}
          </Link>
        )
      }
    />
  );
};

const useVisits = (branchId: number | undefined, date: string, live: boolean) =>
  useQuery({
    queryKey: staffKeys.attendance(String(branchId ?? ''), date),
    queryFn: () => http.get<Page<Visit>>('/manage/attendance', { branchId, date, size: 100 }),
    // Keeps the desk list current when another device checks members in or out
    refetchInterval: live ? 30_000 : false,
  });

const Desk = ({ branchId }: { branchId: number | undefined }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const { isOwner } = useStaff();
  const today = isoToday();
  const visits = useVisits(branchId, today, true);
  const inputRef = useRef<InputRef>(null);
  const [code, setCode] = useState('');
  const [error, setError] = useState<string | null>(null);
  const search = useDebouncedValue(code.trim());
  const inputId = useId();

  const suggestions = useQuery({
    queryKey: ['staff', 'attendance-search', branchId ?? '', search],
    queryFn: () => http.get<Page<MemberListItem>>('/manage/members', { search, status: 'ACTIVE', branchId, size: 8 }),
    enabled: search.length >= 2,
    staleTime: 60_000,
  });

  const refresh = () => void client.invalidateQueries({ queryKey: ['staff', 'attendance'] });

  const checkIn = useMutation({
    mutationFn: (memberCode: string) => http.post<Visit>('/manage/attendance/check-in', { memberCode, branchId: isOwner ? branchId : undefined }),
    onSuccess: (visit) => {
      void message.success(t('staff.attendance.checkedIn', { name: visit.memberName, time: formatTime(visit.checkInAt) }), 2.5);
      setCode('');
      setError(null);
      refresh();
      inputRef.current?.focus();
    },
    onError: (err, memberCode) => {
      const apiError = toApiError(err);
      if (apiError.code === 'NOT_FOUND') setError(t('staff.attendance.unknownCode', { code: memberCode }));
      else if (apiError.code === 'FORBIDDEN') refresh();
      else if (['DUPLICATE', 'INVALID_STATUS_TRANSITION', 'VALIDATION_ERROR'].includes(apiError.code))
        setError(apiError.fieldErrors[0]?.message ?? apiError.message ?? t('errors.generic'));
      else void message.error(apiError.message ?? t('errors.generic'), 5);
      inputRef.current?.focus();
    },
  });

  const submit = (event?: FormEvent) => {
    event?.preventDefault();
    const value = code.trim().toUpperCase();
    if (!value) return setError(t('staff.attendance.codeRequired'));
    checkIn.mutate(value);
  };

  if (toApiError(visits.error).code === 'FORBIDDEN') return <AttendanceOff />;

  const rows = visits.data?.items ?? [];
  const inside = rows.filter((v) => !v.checkOutAt).length;

  return (
    <>
      <form className="pp-surface pp-attendance-desk" onSubmit={submit} noValidate>
        <label className="pp-field__label" htmlFor={inputId}>
          {t('staff.attendance.codeLabel')}
        </label>
        <AutoComplete
          value={code}
          onChange={(v: string) => {
            setCode(v);
            setError(null);
          }}
          onSelect={(v: string) => {
            setCode(v);
            checkIn.mutate(v);
          }}
          options={
            search.length >= 2
              ? (suggestions.data?.items ?? []).map((m) => ({ value: m.memberCode ?? '', label: `${m.fullName} · ${m.memberCode}` }))
              : []
          }
          className="pp-attendance-desk__input"
        >
          <Input
            ref={inputRef}
            id={inputId}
            size="large"
            autoFocus
            autoComplete="off"
            autoCapitalize="characters"
            spellCheck={false}
            placeholder={t('staff.attendance.codePlaceholder')}
            status={error ? 'error' : undefined}
            aria-invalid={!!error}
            aria-describedby={`${inputId}-msg`}
          />
        </AutoComplete>
        <span id={`${inputId}-msg`} className={error ? 'pp-field__error' : 'pp-field__hint'} role={error ? 'alert' : undefined}>
          {error ?? t('staff.attendance.codeHint')}
        </span>
        <Button type="primary" size="large" htmlType="submit" loading={checkIn.isPending} block>
          {t('staff.attendance.checkIn')}
        </Button>
      </form>
      <Section
        title={t('staff.attendance.today')}
        id="pp-attendance-today"
        action={<span className="pp-staff-caption" aria-live="polite">{t('staff.attendance.inside', { count: inside, value: formatNumber(inside) })}</span>}
      >
        <VisitList query={visits} canCheckOut empty={t('staff.attendance.emptyToday')} />
      </Section>
    </>
  );
};

const History = ({ branchId, date, onDate }: { branchId: number | undefined; date: string; onDate: (date: string | null) => void }) => {
  const { t } = useTranslation();
  const today = isoToday();
  const day = date || today;
  const visits = useVisits(branchId, day, false);
  const pickerId = useId();
  if (toApiError(visits.error).code === 'FORBIDDEN') return <AttendanceOff />;
  return (
    <>
      <div className="pp-field">
        <label className="pp-field__label" htmlFor={pickerId}>
          {t('staff.attendance.date')}
        </label>
        <DatePicker
          id={pickerId}
          className="pp-date-input"
          value={dayjs(day)}
          onChange={(v) => onDate(v && v.format('YYYY-MM-DD') !== today ? v.format('YYYY-MM-DD') : null)}
          format="DD MMM YYYY"
          inputReadOnly
          allowClear={false}
          maxDate={dayjs(today)}
        />
      </div>
      <Section title={t('staff.attendance.visitsOn', { date: formatDay(day) })} id="pp-attendance-history">
        <VisitList query={visits} empty={t('staff.attendance.emptyDay')} />
      </Section>
    </>
  );
};

const VisitList = ({ query, canCheckOut, empty }: { query: ReturnType<typeof useVisits>; canCheckOut?: boolean; empty: string }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const checkOut = useMutation({
    mutationFn: (visit: Visit) => http.patch<Visit>(`/manage/attendance/${visit.id}/check-out`),
    onSuccess: (visit) => void message.success(t('staff.attendance.checkedOut', { name: visit.memberName }), 2.5),
    onError: (error) => void message.error(toApiError(error).message ?? t('errors.generic'), 5),
    onSettled: () => void client.invalidateQueries({ queryKey: ['staff', 'attendance'] }),
  });

  if (query.isLoading) return <PageSkeleton variant="list" />;
  if (query.error) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  const rows = query.data?.items ?? [];
  if (!rows.length) return <p className="pp-muted">{empty}</p>;
  return (
    <ul className="pp-staff-list" aria-label={t('staff.attendance.visits')}>
      {rows.map((v) => (
        <li key={v.id} className={`pp-surface pp-staff-card${v.checkOutAt ? ' pp-staff-card--muted' : ''}`}>
          <div className="pp-staff-card__top">
            <span className="pp-staff-card__title" title={v.memberName}>
              {v.memberName}
            </span>
            <span className="pp-staff-card__time">{v.memberCode}</span>
          </div>
          <p className="pp-staff-card__meta">
            {t('staff.attendance.in', { time: formatTime(v.checkInAt) })}
            {v.checkOutAt && ` · ${t('staff.attendance.out', { time: formatTime(v.checkOutAt) })}`}
          </p>
          {canCheckOut && !v.checkOutAt && (
            <div className="pp-staff-card__actions">
              <Button
                onClick={() => checkOut.mutate(v)}
                loading={checkOut.isPending && checkOut.variables?.id === v.id}
                aria-label={t('staff.attendance.checkOutNamed', { name: v.memberName })}
              >
                {t('staff.attendance.checkOut')}
              </Button>
            </div>
          )}
        </li>
      ))}
    </ul>
  );
};
