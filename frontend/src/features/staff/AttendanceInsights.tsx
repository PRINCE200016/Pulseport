import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { App, Button, Tag } from 'antd';
import { CheckCircleFilled, WhatsAppOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { minutesSince, type AttendanceSummary, type NotComingMember, type PunchVisit } from '../../api/attendance';
import { PageSkeleton, StatCard, StatGrid } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import i18n from '../../i18n/i18n';
import { formatDay, formatMinutes, formatNumber, toDate } from '../../utils/format';
import { whatsappLink } from '../../utils/whatsapp';
import { PhoneLink } from './components';
import { useStaff } from './api';
import { usePlanFeatures } from '../../components/plans/features';
import { NOT_COMING_LIST_DAYS } from './WhatsappPage';
import './staff.css';

/** Days without a visit that count as "not coming" (user decision). */
export const NOT_COMING_DAYS = 7;

export const attendanceKeys = {
  summary: (branchId: string) => ['staff', 'attendance', 'summary', branchId] as const,
  inside: (branchId: string) => ['staff', 'attendance', 'inside', branchId] as const,
  notComing: (branchId: string) => ['staff', 'attendance', 'not-coming', branchId] as const,
};

const time = (iso?: string) =>
  iso ? new Intl.DateTimeFormat(i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN', { hour: 'numeric', minute: '2-digit' }).format(toDate(iso)) : '';

/**
 * Dashboard attendance row (M7.13): came today, inside now, not yet today, not coming 7+ days.
 * Owners see their BranchScope; branch admins their branch. Hidden when attendance is not available.
 */
export const AttendanceKpis = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const { base } = useStaff();
  const query = useQuery({
    queryKey: attendanceKeys.summary(branchId),
    queryFn: () => http.get<AttendanceSummary>('/manage/attendance/summary', { branchId }),
    refetchOnWindowFocus: true,
  });
  if (query.isError) return null;
  const s = query.data;
  const to = (tab?: string) => {
    const params = new URLSearchParams();
    if (tab) params.set('tab', tab);
    if (branchId) params.set('branchId', branchId);
    const qs = params.toString();
    return `${base}/attendance${qs ? `?${qs}` : ''}`;
  };
  return (
    <section aria-label={t('staff.punch.kpiLabel')} className="pp-attendance-kpis">
      <StatGrid>
        <StatCard label={t('staff.punch.cameToday')} value={formatNumber(s?.cameToday ?? 0)} loading={query.isLoading} to={to()} />
        <StatCard label={t('staff.punch.insideNow')} value={formatNumber(s?.insideNow ?? 0)} loading={query.isLoading} to={to('inside')} />
        <StatCard
          label={t('staff.punch.notYetToday')}
          value={formatNumber(s?.notYetToday ?? 0)}
          loading={query.isLoading}
          tone={(s?.notYetToday ?? 0) > 0 ? 'attention' : 'neutral'}
          to={to()}
        />
        <StatCard
          label={t('staff.punch.notComing', { count: NOT_COMING_DAYS })}
          value={formatNumber(s?.notComing7Days ?? 0)}
          loading={query.isLoading}
          tone={(s?.notComing7Days ?? 0) > 0 ? 'attention' : 'neutral'}
          to={to('not-coming')}
        />
      </StatGrid>
    </section>
  );
};

/** Ticks every 30 s so elapsed times stay current. */
const useNow = () => {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 30_000);
    return () => window.clearInterval(timer);
  }, []);
  return now;
};

/** Attendance › Inside now: open visits (under 3 hours) with how long and Check out. */
export const InsideNow = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const now = useNow();
  const query = useQuery({
    queryKey: attendanceKeys.inside(branchId),
    queryFn: () => http.get<PunchVisit[]>('/manage/attendance/inside', { branchId }),
    refetchOnWindowFocus: true,
    refetchInterval: 60_000,
  });
  if (query.isLoading) return <PageSkeleton variant="list" />;
  if (query.error) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  const rows = query.data ?? [];
  if (!rows.length) return <p className="pp-muted">{t('staff.punch.insideEmpty')}</p>;
  return (
    <>
      <p className="pp-staff-caption" aria-live="polite">
        {t('staff.punch.insideCount', { count: rows.length })}
      </p>
      <ul className="pp-staff-list" aria-label={t('staff.punch.insideNow')}>
        {rows.map((v) => (
          <InsideRow key={v.id} visit={v} now={now} />
        ))}
      </ul>
    </>
  );
};

const InsideRow = ({ visit: v, now }: { visit: PunchVisit; now: number }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const { base } = useStaff();
  const client = useQueryClient();
  const checkOut = useMutation({
    mutationFn: () => http.patch<PunchVisit>(`/manage/attendance/${v.id}/check-out`),
    onSuccess: () => void message.success(t('staff.attendance.checkedOut', { name: v.memberName }), 2.5),
    onError: (err) => void message.error(toApiError(err).message ?? t('errors.generic'), 5),
    onSettled: () => void client.invalidateQueries({ queryKey: ['staff', 'attendance'] }),
  });
  return (
    <li className="pp-surface pp-staff-card" aria-label={v.memberName}>
      <div className="pp-staff-card__top">
        <Link className="pp-staff-card__title" to={`${base}/members/${v.memberId}`} title={v.memberName}>
          {v.memberName}
        </Link>
        <span className="pp-staff-card__time pp-stat">{formatMinutes(minutesSince(v.checkInAt, now))}</span>
      </div>
      <p className="pp-staff-card__meta">
        {[v.memberCode, t('staff.attendance.in', { time: time(v.checkInAt) }), v.method === 'APP' ? t('staff.punch.byApp') : v.method === 'SELF' ? t('staff.attendance.selfCheckIn') : null]
          .filter(Boolean)
          .join(' · ')}
      </p>
      <div className="pp-staff-card__actions">
        <PhoneLink phone={v.memberPhone} name={v.memberName} icon />
        <Button loading={checkOut.isPending} onClick={() => checkOut.mutate()} aria-label={t('staff.attendance.checkOutFor', { name: v.memberName })}>
          {t('staff.attendance.checkOut')}
        </Button>
      </div>
    </li>
  );
};

/** Attendance › Not coming: active members without a visit for 7+ days, longest first; call or WhatsApp. */
export const NotComing = ({ branchId }: { branchId: string }) => {
  const { t } = useTranslation();
  const { base, isOwner } = useStaff();
  const query = useQuery({
    queryKey: attendanceKeys.notComing(branchId),
    queryFn: () => http.get<NotComingMember[]>('/manage/attendance/not-coming', { days: NOT_COMING_DAYS, branchId }),
  });
  // With the gym's WhatsApp tools: the ready message in the member's language, and a record of the send (#8)
  const features = usePlanFeatures();
  const reminders = useQuery({
    queryKey: notComingRemindersKey(branchId),
    queryFn: () => http.get<Page<ReminderRow>>('/manage/whatsapp/lists/NOT_COMING', { days: NOT_COMING_LIST_DAYS, branchId, size: 100 }),
    enabled: features.has('WHATSAPP_TOOLS'),
  });
  const reminderFor = new Map((reminders.data?.items ?? []).map((r) => [r.targetId, r]));
  if (query.isLoading) return <PageSkeleton variant="list" />;
  if (query.error) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  const rows = query.data ?? [];
  return (
    <>
      <p className="pp-staff-caption">{t('staff.punch.notComingHint', { count: NOT_COMING_DAYS })}</p>
      {!rows.length ? (
        <p className="pp-muted">{t('staff.punch.notComingEmpty')}</p>
      ) : (
        <ul className="pp-staff-list pp-card-list__items" aria-label={t('staff.punch.notComing', { count: NOT_COMING_DAYS })}>
          {rows.map((m) => (
            <li key={m.memberId} className="pp-surface pp-staff-card" aria-label={m.fullName}>
              <div className="pp-staff-card__top">
                <Link className="pp-staff-card__title" to={`${base}/members/${m.memberId}`} title={m.fullName}>
                  {m.fullName}
                </Link>
                <span className="pp-status-tag pp-status-tag--warning">
                  <span className="pp-status-tag__dot" aria-hidden="true" />
                  {m.daysSince == null ? t('staff.punch.neverCame') : t('staff.attendance.daysAway', { count: m.daysSince })}
                </span>
              </div>
              <p className="pp-staff-card__meta">
                {[m.memberCode, isOwner ? m.branchName : null, m.lastVisit ? t('staff.attendance.lastVisit', { date: formatDay(m.lastVisit) }) : null]
                  .filter(Boolean)
                  .join(' · ')}
              </p>
              {m.phone && (
                <div className="pp-staff-card__actions">
                  <PhoneLink phone={m.phone} name={m.fullName} icon />
                  {reminderFor.get(m.memberId) ? (
                    <NudgeLink row={reminderFor.get(m.memberId)!} branchId={branchId} />
                  ) : (
                    <a
                      className="pp-icon-btn pp-pressable pp-whatsapp"
                      href={whatsappLink(m.phone, t('staff.attendance.missYou', { name: m.fullName?.split(' ')[0] ?? '' }))}
                      target="_blank"
                      rel="noopener noreferrer"
                      aria-label={t('staff.enquiries.whatsapp', { name: m.fullName })}
                    >
                      <WhatsAppOutlined aria-hidden="true" />
                    </a>
                  )}
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </>
  );
};

type ReminderRow = Schemas['WhatsappReminderRow'];
const notComingRemindersKey = (branchId: string) => ['staff', 'whatsapp', 'list', 'NOT_COMING', branchId, 'kpi'] as const;

/**
 * One tap from the "not coming" list (#8, D77): WhatsApp opens with the gym's message in the
 * member's language, and the send is recorded once a day so the list shows it was done.
 */
const NudgeLink = ({ row, branchId }: { row: ReminderRow; branchId: string }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const send = useMutation({
    mutationFn: () => http.post<Schemas['WhatsappSend']>('/manage/whatsapp/sends', { kind: 'NOT_COMING', targetId: row.targetId, refKey: row.refKey }),
    onSuccess: (sent) =>
      client.setQueryData<Page<ReminderRow>>(notComingRemindersKey(branchId), (page) =>
        page && { ...page, items: page.items.map((r) => (r.targetId === row.targetId ? { ...r, sentAt: sent.sentAt, sentByName: sent.sentByName } : r)) },
      ),
    // WhatsApp opened anyway; only the "sent" mark is missing
    onError: (error) => void message.warning(toApiError(error).message || t('staff.whatsapp.notRecorded')),
  });
  return (
    <>
      {row.sentAt && (
        <Tag className="pp-wa-sent" icon={<CheckCircleFilled aria-hidden="true" />}>
          {t('staff.whatsapp.sent')}
        </Tag>
      )}
      <a
        className="pp-icon-btn pp-pressable pp-whatsapp"
        href={whatsappLink(row.phone ?? '', row.message ?? '')}
        target="_blank"
        rel="noopener noreferrer"
        onClick={() => send.mutate()}
        aria-label={t(row.sentAt ? 'staff.whatsapp.sendAgainTo' : 'staff.whatsapp.sendTo', { name: row.name })}
      >
        <WhatsAppOutlined aria-hidden="true" />
      </a>
    </>
  );
};
