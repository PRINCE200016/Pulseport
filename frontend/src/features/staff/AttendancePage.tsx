import { useEffect, useId, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import dayjs from 'dayjs';
import { App, Button, DatePicker, Input, Segmented, Select, type InputRef } from 'antd';
import { LoginOutlined, PhoneOutlined, WhatsAppOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { toApiError } from '../../api/errors';
import { EmptyState, PageHeader, PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDay, isoToday, toDate } from '../../utils/format';
import i18n from '../../i18n/i18n';
import { usePlanFeatures } from '../../components/plans/features';
import { whatsappLink } from '../../utils/whatsapp';
import { staffKeys, useOwnerBranches, useStaff, type AtRiskMember, type Visit } from './api';
import { InsideNow, NotComing } from './AttendanceInsights';
import './staff.css';

const time = (iso?: string) =>
  iso ? new Intl.DateTimeFormat(i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN', { hour: 'numeric', minute: '2-digit' }).format(toDate(iso)) : '';

/**
 * Attendance (13.2.14): the desk checks members in by code and out from today's list; any other
 * date is read-only history. Only for branches with attendance on; the owner picks the branch.
 */
export const AttendancePage = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const { values, set } = useUrlState(['date', 'branchId', 'tab'] as const);
  const tab = values.tab === 'inside' || values.tab === 'not-coming' ? values.tab : 'today';
  const today = isoToday();
  const date = values.date && values.date <= today ? values.date : today;
  const branches = useOwnerBranches(isOwner);
  const enabled = (branches.data?.items ?? []).filter((b) => b.status === 'ACTIVE' && b.attendanceEnabled);
  const branchId = isOwner ? (enabled.some((b) => String(b.id) === values.branchId) ? values.branchId : String(enabled[0]?.id ?? '')) : '';
  const branchSelectId = useId();
  const ready = !isOwner || !!branchId;
  const features = usePlanFeatures();

  const visits = useQuery({
    queryKey: staffKeys.attendance(date, branchId),
    queryFn: () => http.get<Page<Visit>>('/manage/attendance', { date, branchId, size: 100 }),
    enabled: ready && tab === 'today',
  });
  const off = (isOwner && branches.isSuccess && !enabled.length) || toApiError(visits.error).code === 'FORBIDDEN';

  const header = <PageHeader title={t('staff.attendance.title')} />;
  if (isOwner && branches.isLoading) return <div className="pp-page">{header}<PageSkeleton variant="list" /></div>;
  if (off)
    return (
      <div className="pp-page">
        {header}
        <EmptyState
          title={t('staff.attendance.off')}
          description={isOwner ? t('staff.attendance.offOwner') : t('staff.attendance.offBranch')}
          action={
            isOwner ? (
              <Link className="pp-button-link pp-pressable" to="/owner/branches">
                {t('staff.common.openBranches')}
              </Link>
            ) : undefined
          }
        />
      </div>
    );

  const items = visits.data?.items ?? [];
  const inside = items.filter((v) => !v.checkOutAt).length;
  return (
    <div className="pp-page">
      {header}
      <div className="pp-attendance-filters" hidden={!isOwner && tab !== 'today'}>
        {isOwner && (
          <div className="pp-field">
            <label className="pp-field__label" htmlFor={branchSelectId}>
              {t('staff.scope.label')}
            </label>
            <Select
              id={branchSelectId}
              value={branchId}
              onChange={(v: string) => set({ branchId: v })}
              options={enabled.map((b) => ({ value: String(b.id), label: b.name }))}
              popupMatchSelectWidth={false}
            />
          </div>
        )}
        {tab === 'today' && (
          <div className="pp-field">
            <label className="pp-field__label" htmlFor={`${branchSelectId}-date`}>
              {t('staff.attendance.date')}
            </label>
            <DatePicker
              id={`${branchSelectId}-date`}
              value={dayjs(date)}
              format="DD MMM YYYY"
              inputReadOnly
              allowClear={false}
              maxDate={dayjs(today)}
              onChange={(v) => set({ date: v && v.format('YYYY-MM-DD') !== today ? v.format('YYYY-MM-DD') : null })}
            />
          </div>
        )}
      </div>

      {/* Today (desk and visits), who is inside now, and who has not come for 7+ days (M7.13) */}
      <div className="pp-tabs-bar pp-scroll-x">
        <Segmented
          value={tab}
          onChange={(v) => set({ tab: v === 'today' ? null : String(v), date: null })}
          aria-label={t('staff.punch.tabsLabel')}
          options={[
            { value: 'today', label: t('staff.punch.tabToday') },
            { value: 'inside', label: t('staff.punch.insideNow') },
            { value: 'not-coming', label: t('staff.punch.tabNotComing') },
          ]}
        />
      </div>

      {tab === 'inside' ? (
        <InsideNow branchId={branchId} />
      ) : tab === 'not-coming' ? (
        <NotComing branchId={branchId} />
      ) : (
        <>
          {date === today && <AttendanceDesk branchId={branchId} />}

          <Section
            title={date === today ? t('staff.attendance.today') : t('staff.attendance.on', { date: formatDay(date) })}
            id="pp-attendance-list"
            action={visits.data ? <span className="pp-staff-caption" aria-live="polite">{t('staff.attendance.counts', { total: items.length, inside })}</span> : undefined}
          >
            {visits.isLoading ? (
              <PageSkeleton variant="list" />
            ) : visits.error ? (
              <QueryError error={visits.error} onRetry={() => void visits.refetch()} />
            ) : !items.length ? (
              <p className="pp-muted">{date === today ? t('staff.attendance.emptyToday') : t('staff.attendance.empty')}</p>
            ) : (
              <ul className="pp-staff-list" aria-labelledby="pp-attendance-list">
                {items.map((v) => (
                  <VisitRow key={v.id} visit={v} canCheckOut={date === today} />
                ))}
              </ul>
            )}
          </Section>

          {!features.loading && features.has('SELF_CHECK_IN') && <AtRiskSection branchId={branchId} />}
        </>
      )}
    </div>
  );
};

/** AttendanceDesk (Design.md 7.3): large code input with autofocus and a Check in button. */
const AttendanceDesk = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const inputRef = useRef<InputRef>(null);
  const id = useId();
  const [code, setCode] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [announce, setAnnounce] = useState('');
  useEffect(() => inputRef.current?.focus(), [branchId]);

  const checkIn = useMutation({
    mutationFn: () => http.post<Visit>('/manage/attendance/check-in', { memberCode: code.trim().toUpperCase(), branchId: branchId ? Number(branchId) : undefined }),
    onSuccess: (visit) => {
      const text = t('staff.attendance.checkedIn', { name: visit.memberName });
      void message.success(text, 2.5);
      setAnnounce(text);
      setCode('');
      void client.invalidateQueries({ queryKey: ['staff', 'attendance'] });
      inputRef.current?.focus();
    },
    onError: (err) => {
      const apiError = toApiError(err);
      setError(
        apiError.code === 'NOT_FOUND'
          ? t('staff.attendance.unknownCode')
          : apiError.code === 'DUPLICATE'
            ? t('staff.attendance.alreadyIn')
            : apiError.message ?? t('errors.generic'),
      );
      inputRef.current?.focus();
    },
  });

  const submit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!code.trim()) return setError(t('staff.attendance.codeRequired'));
    setError(null);
    checkIn.mutate();
  };

  return (
    <form className="pp-surface pp-attendance-desk" onSubmit={submit} noValidate aria-label={t('staff.attendance.desk')}>
      <label className="pp-field__label" htmlFor={id}>
        {t('staff.attendance.codeLabel')}
      </label>
      <div className="pp-attendance-desk__row">
        <Input
          ref={inputRef}
          id={id}
          size="large"
          className="pp-attendance-desk__input"
          value={code}
          onChange={(e) => {
            setCode(e.target.value);
            setError(null);
          }}
          placeholder="GYM0007-M0042"
          autoComplete="off"
          autoCapitalize="characters"
          spellCheck={false}
          maxLength={20}
          status={error ? 'error' : undefined}
          aria-invalid={!!error}
          aria-describedby={error ? `${id}-error` : `${id}-hint`}
        />
        <Button type="primary" size="large" htmlType="submit" icon={<LoginOutlined />} loading={checkIn.isPending}>
          {t('staff.attendance.checkIn')}
        </Button>
      </div>
      {error ? (
        <span id={`${id}-error`} className="pp-field__error" role="alert">
          {error}
        </span>
      ) : (
        <span id={`${id}-hint`} className="pp-field__hint">
          {t('staff.attendance.codeHint')}
        </span>
      )}
      <span className="pp-visually-hidden" role="status">
        {announce}
      </span>
    </form>
  );
};

const VisitRow = ({ visit: v, canCheckOut }: { visit: Visit; canCheckOut: boolean }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const { base } = useStaff();
  const client = useQueryClient();
  const checkOut = useMutation({
    mutationFn: () => http.patch<Visit>(`/manage/attendance/${v.id}/check-out`),
    onSuccess: () => {
      void message.success(t('staff.attendance.checkedOut', { name: v.memberName }), 2.5);
      void client.invalidateQueries({ queryKey: ['staff', 'attendance'] });
    },
    onError: (err) => {
      void message.error(toApiError(err).message ?? t('errors.generic'), 5);
      void client.invalidateQueries({ queryKey: ['staff', 'attendance'] });
    },
  });
  return (
    <li className="pp-surface pp-staff-card" aria-label={v.memberName}>
      <div className="pp-staff-card__top">
        <Link className="pp-staff-card__title" to={`${base}/members/${v.memberId}`} title={v.memberName}>
          {v.memberName}
        </Link>
        <span className="pp-staff-card__time pp-stat">
          {v.checkOutAt ? t('staff.attendance.range', { from: time(v.checkInAt), to: time(v.checkOutAt) }) : t('staff.attendance.in', { time: time(v.checkInAt) })}
        </span>
      </div>
      <p className="pp-staff-card__meta">
        {[v.memberCode, v.method === 'APP' ? t('staff.punch.byApp') : v.method === 'SELF' ? t('staff.attendance.selfCheckIn') : null]
          .filter(Boolean)
          .join(' · ')}
      </p>
      {canCheckOut && !v.checkOutAt && (
        <div className="pp-staff-card__actions">
          <Button loading={checkOut.isPending} onClick={() => checkOut.mutate()} aria-label={t('staff.attendance.checkOutFor', { name: v.memberName })}>
            {t('staff.attendance.checkOut')}
          </Button>
        </div>
      )}
    </li>
  );
};

const AT_RISK_DAYS = ['14', '21', '30'] as const;

/** Members who stopped coming (M7.3): visited before, quiet for the chosen days; call or WhatsApp them. */
const AtRiskSection = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const { base } = useStaff();
  const [days, setDays] = useState<string>('14');
  const query = useQuery({
    queryKey: staffKeys.atRisk(days, branchId),
    queryFn: () => http.get<AtRiskMember[]>('/manage/attendance/at-risk', { days, branchId }),
  });
  const rows = query.data ?? [];
  return (
    <Section
      title={t('staff.attendance.atRisk')}
      id="pp-at-risk"
      action={
        <Segmented
          size="small"
          value={days}
          onChange={(v) => setDays(String(v))}
          aria-label={t('staff.attendance.quietFor')}
          options={AT_RISK_DAYS.map((d) => ({ value: d, label: t('staff.attendance.days', { count: Number(d) }) }))}
        />
      }
    >
      <p className="pp-staff-caption">{t('staff.attendance.atRiskHint', { count: Number(days) })}</p>
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : !rows.length ? (
        <p className="pp-muted">{t('staff.attendance.atRiskEmpty')}</p>
      ) : (
        <ul className="pp-staff-list pp-card-list__items" aria-labelledby="pp-at-risk">
          {rows.map((m) => (
            <li key={m.memberId} className="pp-surface pp-staff-card" aria-label={m.fullName}>
              <div className="pp-staff-card__top">
                <Link className="pp-staff-card__title" to={`${base}/members/${m.memberId}`} title={m.fullName}>
                  {m.fullName}
                </Link>
                <span className="pp-status-tag pp-status-tag--warning">
                  <span className="pp-status-tag__dot" aria-hidden="true" />
                  {t('staff.attendance.daysAway', { count: m.daysSinceLastVisit ?? 0 })}
                </span>
              </div>
              <p className="pp-staff-card__meta">
                {[m.memberCode, m.branchName, t('staff.attendance.lastVisit', { date: formatDay(m.lastVisit) })].filter(Boolean).join(' · ')}
              </p>
              <div className="pp-staff-card__actions">
                <a className="pp-icon-btn pp-pressable" href={`tel:${m.phone}`} aria-label={t('staff.call', { name: m.fullName })}>
                  <PhoneOutlined aria-hidden="true" />
                </a>
                <a
                  className="pp-icon-btn pp-pressable pp-whatsapp"
                  href={whatsappLink(m.phone, t('staff.attendance.missYou', { name: m.fullName?.split(' ')[0] ?? '' }))}
                  target="_blank"
                  rel="noopener noreferrer"
                  aria-label={t('staff.enquiries.whatsapp', { name: m.fullName })}
                >
                  <WhatsAppOutlined aria-hidden="true" />
                </a>
              </div>
            </li>
          ))}
        </ul>
      )}
    </Section>
  );
};
