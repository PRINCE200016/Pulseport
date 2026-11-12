import { useEffect, useState } from 'react';
import { App, Button } from 'antd';
import { EnvironmentOutlined, LoginOutlined, LogoutOutlined, QrcodeOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { minutesSince, type CurrentAttendance, type PunchVisit } from '../../../api/attendance';
import i18n from '../../../i18n/i18n';
import { formatMinutes, toDate } from '../../../utils/format';
import { QuickLogSheet } from '../../workoutLog/QuickLogSheet';
import '../member.css';

export const punchKeys = { current: ['me', 'attendance', 'current'] as const };

const time = (iso?: string) =>
  iso ? new Intl.DateTimeFormat(i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN', { hour: 'numeric', minute: '2-digit' }).format(toDate(iso)) : '';

/** The current time, ticking every 30 s while mounted, for the "35 min" counter. */
const useNow = () => {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 30_000);
    return () => window.clearInterval(timer);
  }, []);
  return now;
};

/** The punch-in body when the branch has a punch-in area (D69). */
type PunchLocation = { latitude: number; longitude: number; accuracyM: number };

/**
 * One fresh location fix for a punch-in, or null when it is unavailable, denied or too slow; the
 * server then answers LOCATION_REQUIRED and the member scans the QR instead. Never kept.
 */
export const currentLocation = (): Promise<PunchLocation | null> =>
  new Promise((resolve) => {
    if (!('geolocation' in navigator)) return resolve(null);
    navigator.geolocation.getCurrentPosition(
      (p) => resolve({ latitude: p.coords.latitude, longitude: p.coords.longitude, accuracyM: Math.round(p.coords.accuracy) }),
      () => resolve(null),
      { enableHighAccuracy: true, timeout: 15_000, maximumAge: 0 },
    );
  });

const LOCATION_ERRORS = ['LOCATION_REQUIRED', 'LOCATION_TOO_FAR'];

/**
 * Punch in / Punch out on member Home (M7.13). Out: a big Punch in button (the branch QR still
 * works). In: since when and for how long, with Punch out. A visit counts as inside for
 * autoOutMinutes without a punch-out. Hidden when the gym's plan has no attendance.
 */
export const PunchCard = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const now = useNow();
  // A punch-in refused for the location (D69): its message, with the QR as the other way in
  const [locationProblem, setLocationProblem] = useState<string | null>(null);
  const [locating, setLocating] = useState(false);
  // After a punch-out: "Done for today? Log your workout" (D94)
  const [logAfter, setLogAfter] = useState(false);
  const current = useQuery({
    queryKey: punchKeys.current,
    queryFn: () => http.get<CurrentAttendance>('/me/attendance/current'),
    refetchOnWindowFocus: true,
  });

  const refresh = () => {
    void client.invalidateQueries({ queryKey: punchKeys.current });
    // Attendance history and Home streak-like views
    void client.invalidateQueries({ queryKey: ['me', 'attendance'] });
  };
  const setVisit = (visit: PunchVisit | undefined) =>
    client.setQueryData<CurrentAttendance>(punchKeys.current, (old) =>
      old ? { ...old, visit, punchInAllowed: !visit && !old.reason } : old,
    );

  const geofenceRequired = current.data?.geofenceRequired === true;
  const punchIn = useMutation({
    mutationFn: async () => {
      setLocationProblem(null);
      if (!geofenceRequired) return http.post<PunchVisit>('/me/attendance/punch-in');
      setLocating(true);
      const location = await currentLocation().finally(() => setLocating(false));
      // Sent once with this request and not kept anywhere
      return http.post<PunchVisit>('/me/attendance/punch-in', location ?? undefined);
    },
    onSuccess: (visit) => {
      setVisit(visit);
      void message.success(t('member.punch.inDone', { time: time(visit.checkInAt) }), 2.5);
      refresh();
    },
    onError: (error) => {
      // 422: already inside, or already visited today (one visit a day, D62): say so, not an error
      const apiError = toApiError(error);
      if (LOCATION_ERRORS.includes(apiError.code)) return setLocationProblem(apiError.message ?? t('member.punch.geoFailed'));
      if (apiError.code === 'INVALID_STATUS_TRANSITION') void message.info(apiError.message ?? t('member.punch.doneToday'), 4);
      else void message.error(apiError.message ?? t('errors.generic'), 5);
      refresh();
    },
  });

  const punchOut = useMutation({
    mutationFn: () => http.post<PunchVisit>('/me/attendance/punch-out'),
    onSuccess: () => {
      setVisit(undefined);
      void message.success(t('member.punch.outDone'), 2.5);
      refresh();
      setLogAfter(true);
    },
    onError: (error) => {
      // 422: the visit was already counted out (auto-out after 3 hours, or by the desk)
      if (toApiError(error).code === 'INVALID_STATUS_TRANSITION') void message.info(t('member.punch.alreadyOut'), 4);
      else void message.error(toApiError(error).message ?? t('errors.generic'), 5);
      refresh();
    },
  });

  const data = current.data;
  if (!data || data.reason === 'FEATURE_OFF') return null;
  const visit = data.visit;
  // One visit a day (D62): after it, show when it was instead of a button
  const done = !visit && data.reason === 'DONE_TODAY' ? data.todayVisit : undefined;
  const doneOut = done && (done.checkOutAt ?? (done.checkInAt ? new Date(new Date(done.checkInAt).getTime() + (data.autoOutMinutes ?? 180) * 60_000).toISOString() : undefined));
  const busy = punchIn.isPending || punchOut.isPending;

  return (
    <section className={`pp-member-card pp-punch${visit ? ' pp-punch--in' : ''}`} aria-labelledby="pp-punch-title">
      <div className="pp-punch__text">
        <h2 id="pp-punch-title" className="pp-punch__title">
          {visit ? t('member.punch.inTitle') : data.reason === 'DONE_TODAY' ? t('member.punch.doneTitle') : t('member.punch.outTitle')}
        </h2>
        {visit ? (
          <p className="pp-punch__status pp-stat" role="status">
            {t('member.punch.since', { time: time(visit.checkInAt), duration: formatMinutes(minutesSince(visit.checkInAt, now)) })}
          </p>
        ) : done ? (
          <p className="pp-punch__status" role="status">
            {t(done.checkOutAt ? 'member.punch.doneVisit' : 'member.punch.doneVisitAuto', { in: time(done.checkInAt), out: time(doneOut) })}
          </p>
        ) : data.reason === 'DONE_TODAY' ? (
          <p className="pp-punch__reason">{t('member.punch.doneToday')}</p>
        ) : data.reason ? (
          <p className="pp-punch__reason">{t(`member.punch.reason.${data.reason}`)}</p>
        ) : null}
      </div>
      {visit ? (
        <>
          <Button size="large" block icon={<LogoutOutlined />} loading={punchOut.isPending} disabled={busy} onClick={() => punchOut.mutate()}>
            {t('member.punch.out')}
          </Button>
          <p className="pp-punch__hint">{t('member.punch.autoOut', { count: Math.round((data.autoOutMinutes ?? 180) / 60) })}</p>
        </>
      ) : data.punchInAllowed ? (
        <>
          <Button type="primary" size="large" block icon={<LoginOutlined />} loading={punchIn.isPending} disabled={busy} onClick={() => punchIn.mutate()}>
            {locating ? t('member.punch.locating') : t('member.punch.in')}
          </Button>
          {locationProblem ? (
            <div className="pp-punch__problem" role="alert">
              <p>{locationProblem}</p>
              <p className="pp-punch__qr">
                <QrcodeOutlined aria-hidden="true" /> {t('member.punch.scanInstead')}
              </p>
            </div>
          ) : geofenceRequired ? (
            <p className="pp-punch__hint">
              <EnvironmentOutlined aria-hidden="true" /> {t('member.punch.geoHint')}
            </p>
          ) : null}
          {!locationProblem && (
            <p className="pp-punch__hint">
              <QrcodeOutlined aria-hidden="true" /> {t('member.punch.qrHint')}
            </p>
          )}
        </>
      ) : null}
      <QuickLogSheet open={logAfter} title={t('workoutLog.doneForToday')} onClose={() => setLogAfter(false)} />
    </section>
  );
};
