import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { App, Button } from 'antd';
import { BellOutlined, QrcodeOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { minutesSince, type CurrentAttendance, type PunchVisit } from '../../api/attendance';
import { PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/state';
import { initials } from '../../components/AccountSheet';
import { formatMinutes, formatNumber, isoToday, toDate } from '../../utils/format';
import { DEFAULT_GOALS, useHome } from '../member/api';
import { currentLocation, punchKeys } from '../member/components/PunchCard';
import { SetupBanner } from '../member/setup/SetupBanner';
import { gameKeys, levelProgress, useGame, usePlans, workoutPlan, XP } from './game';
import { Pulsy, Rings, SlideToConfirm } from './parts';
import { NextClass, RenewalNudge, WeeklyRecapCard } from './TodayExtras';
import { LogWorkoutCard } from '../workoutLog/LogWorkoutCard';
import { TodayTryChip } from '../workoutLog/BodyBalance';
import { NewReportCard } from '../member/reports/NewReportCard';
import { QuickLogSheet } from '../workoutLog/QuickLogSheet';

const LOCATION_ERRORS = ['LOCATION_REQUIRED', 'LOCATION_TOO_FAR'];

const timeOf = (iso: string | undefined, lang: string) =>
  iso
    ? new Intl.DateTimeFormat(lang === 'hi' ? 'hi-IN' : 'en-IN', {
        hour: 'numeric',
        minute: '2-digit',
      }).format(toDate(iso))
    : '';

/** Today (v3 Home): level, streak, three activity rings with Pulsy, slide to punch in and today's workout. */
export const TodayScreen = () => {
  const { t, i18n } = useTranslation();
  const home = useHome();
  const game = useGame();
  const plans = usePlans();

  if (home.isLoading) return <PageSkeleton variant="memberHome" />;
  if (home.error || !home.data) return <QueryError error={home.error} onRetry={() => void home.refetch()} />;
  const data = home.data;
  const goals = data.goals ?? DEFAULT_GOALS;
  const today = data.today;
  const steps = today?.steps ?? 0;
  const water = today?.waterGlasses ?? 0;
  const plan = workoutPlan(plans.data);
  const workoutMinutes = today?.workoutMinutes ?? 0;
  const workoutPct = plan?.doneToday ? 1 : Math.min(1, workoutMinutes / 45);
  const g = game.data;
  const level = g?.level ?? 1;
  const streak = g?.streakDays ?? data.streak ?? 0;
  const firstName = (data.fullName ?? '').split(/\s+/)[0];
  const lang = i18n.resolvedLanguage ?? 'en';
  const dateLabel = new Intl.DateTimeFormat(lang === 'hi' ? 'hi-IN' : 'en-IN', {
    weekday: 'long',
    day: 'numeric',
    month: 'short',
  }).format(toDate(data.date ?? isoToday()));

  return (
    <>
      <header className="pp-app-hdr">
        <Link
          to="/app/stats"
          className="pp-app-ava"
          style={{
            background: `conic-gradient(var(--a-xp) 0 ${Math.round(levelProgress(g) * 100)}%, var(--a-line) 0)`,
          }}
          aria-label={t('app.today.levelLink', { level })}
        >
          <span aria-hidden="true">{initials(data.fullName)}</span>
          <em aria-hidden="true">L{level}</em>
        </Link>
        <div className="pp-app-hdr__hello">
          <small>{dateLabel}</small>
          <h1>{t('app.today.hello', { name: firstName })} 👋</h1>
        </div>
        <span className="pp-app-streak" role="img" aria-label={t('app.streak', { count: streak })}>
          🔥 {formatNumber(streak)}
        </span>
        <Link to="/app/notifications" className="pp-app-round" aria-label={t('app.notifications')}>
          <BellOutlined />
          {(data.unreadNotifications ?? 0) > 0 && <span className="pp-app-round__dot" />}
        </Link>
      </header>

      <SetupBanner />

      <section className="pp-app-hero" aria-labelledby="pp-app-rings-title">
        <h2 id="pp-app-rings-title" className="pp-visually-hidden">
          {t('app.today.rings')}
        </h2>
        <div className="pp-app-hero__row">
          <Rings
            size={132}
            rings={[
              ['#22C55E', steps / Math.max(1, goals.stepGoal)],
              ['#38BDF8', water / Math.max(1, goals.waterGoal)],
              ['#F97316', workoutPct],
            ]}
          >
            <text x="66" y="74" textAnchor="middle" fontSize="22">
              🔥
            </text>
          </Rings>
          <dl className="pp-app-legend">
            <div>
              <i style={{ background: '#22C55E' }} />
              <dt>{t('app.today.steps')}</dt>
              <dd>
                {formatNumber(steps)} <span>/ {formatNumber(goals.stepGoal)}</span>
              </dd>
            </div>
            <div>
              <i style={{ background: '#38BDF8' }} />
              <dt>{t('app.today.water')}</dt>
              <dd>
                {water} <span>/ {t('app.today.glasses', { count: goals.waterGoal })}</span>
              </dd>
            </div>
            <div>
              <i style={{ background: '#F97316' }} />
              <dt>{t('app.today.workout')}</dt>
              <dd>
                {plan?.doneToday ? (
                  <span>{t('app.today.workoutDone')}</span>
                ) : (
                  <>
                    {workoutMinutes} <span>/ 45 {t('app.min')}</span>
                  </>
                )}
              </dd>
            </div>
          </dl>
        </div>
        {data.buddyMessage && (
          // Tapping Pulsy's line opens the chat (D93)
          <Link to="/app/buddy" className="pp-app-bubble" aria-label={t('app.today.chatWithPulsy', { message: data.buddyMessage })}>
            <Pulsy size={40} />
            <p>{data.buddyMessage}</p>
          </Link>
        )}
      </section>

      <Punch branch={[data.gymName, data.branchName].filter(Boolean).join(' · ')} />

      <RenewalNudge home={data} />
      <NewReportCard />

      <TodayTryChip />
      <LogWorkoutCard xp={XP.workout} guide={!!plan && plan.todayDay != null && !plan.doneToday} />

      {data.membership?.state === 'EXPIRED' && (
        <Link to="/app/me/membership" className="pp-app-state">
          <span className="pp-app-state__dot" style={{ background: 'var(--a-rose)', boxShadow: 'none' }} />
          <p>
            {t('app.today.membershipEnded')}
            <small>{t('app.today.renewHint')}</small>
          </p>
        </Link>
      )}

      <div className="pp-app-sh">
        <h2>{t('app.today.workoutTitle')}</h2>
        <Link to="/app/journey">{t('app.tab.journey')} →</Link>
      </div>
      <div className="pp-app-hscroll">
        {plan && plan.todayDay != null ? (
          <Link to="/app/workout" className="pp-app-wcard pp-app-g-push">
            <span className="pp-app-wcard__tag">{t('app.today.dayTag', { day: plan.todayDay + 1 })}</span>
            <div>
              <b>{plan.workout!.days[plan.todayDay]!.name}</b>
              <small>
                {plan.doneToday
                  ? t('app.today.doneCard')
                  : t('app.today.workoutCard', {
                      count: plan.workout!.days[plan.todayDay]!.exercises.length,
                      xp: XP.workout,
                    })}
              </small>
            </div>
            <span className="pp-app-wcard__art" aria-hidden="true">
              🏋️
            </span>
          </Link>
        ) : (
          <div className="pp-app-wcard pp-app-g-rest">
            <span className="pp-app-wcard__tag">{t('app.today.noPlanTag')}</span>
            <div>
              <b>{t('app.today.noPlan')}</b>
              <small>{t('app.today.noPlanHint')}</small>
            </div>
          </div>
        )}
        <Link to="/app/log" className="pp-app-wcard pp-app-g-cardio">
          <span className="pp-app-wcard__tag">{t('app.today.logTag')}</span>
          <div>
            <b>{t('app.today.logCard')}</b>
            <small>
              {t('app.today.logCardHint', {
                xp: XP.water + XP.sleep + XP.mood,
              })}
            </small>
          </div>
        </Link>
      </div>

      <NextClass />
      <WeeklyRecapCard />
    </>
  );
};

/** Punch in by sliding (one visit a day, D62; punch-in area D69); a punch-in opens the reward screen. */
const Punch = ({ branch }: { branch: string }) => {
  const { t, i18n } = useTranslation();
  const { message } = App.useApp();
  const navigate = useNavigate();
  const client = useQueryClient();
  const [problem, setProblem] = useState<string | null>(null);
  // After a punch-out: "Done for today? Log your workout" (D94)
  const [logAfter, setLogAfter] = useState(false);
  const current = useQuery({
    queryKey: punchKeys.current,
    queryFn: () => http.get<CurrentAttendance>('/me/attendance/current'),
    refetchOnWindowFocus: true,
  });
  const refresh = () => {
    void client.invalidateQueries({ queryKey: punchKeys.current });
    void client.invalidateQueries({ queryKey: ['me', 'attendance'] });
    void client.invalidateQueries({ queryKey: gameKeys.game });
  };
  const geofence = current.data?.geofenceRequired === true;
  const punchIn = useMutation({
    mutationFn: async () => {
      setProblem(null);
      if (!geofence) return http.post<PunchVisit>('/me/attendance/punch-in');
      const location = await currentLocation();
      // Sent once with this request and not kept anywhere
      return http.post<PunchVisit>('/me/attendance/punch-in', location ?? undefined);
    },
    onSuccess: (visit) => {
      refresh();
      navigate('/app/punched', { state: { visit } });
    },
    onError: (error) => {
      const apiError = toApiError(error);
      if (LOCATION_ERRORS.includes(apiError.code)) setProblem(apiError.message ?? t('member.punch.geoFailed'));
      else if (apiError.code === 'INVALID_STATUS_TRANSITION') void message.info(apiError.message ?? t('member.punch.doneToday'), 4);
      else void message.error(apiError.message ?? t('errors.generic'), 5);
      refresh();
    },
  });
  const punchOut = useMutation({
    mutationFn: () => http.post<PunchVisit>('/me/attendance/punch-out'),
    onSuccess: () => {
      void message.success(t('member.punch.outDone'), 2.5);
      refresh();
      setLogAfter(true);
    },
    onError: (error) => {
      void message.info(
        toApiError(error).code === 'INVALID_STATUS_TRANSITION' ? t('member.punch.alreadyOut') : (toApiError(error).message ?? t('errors.generic')),
        4,
      );
      refresh();
    },
  });

  const data = current.data;
  if (!data || data.reason === 'FEATURE_OFF') return null;
  const lang = i18n.resolvedLanguage ?? 'en';
  if (data.visit)
    return (
      <div className="pp-app-state" role="status">
        <span className="pp-app-state__dot" />
        <p>
          {t('app.punch.inside', { time: timeOf(data.visit.checkInAt, lang) })}
          <small>
            {t('app.punch.insideFor', {
              duration: formatMinutes(minutesSince(data.visit.checkInAt, Date.now())),
            })}
          </small>
        </p>
        <Button size="large" loading={punchOut.isPending} onClick={() => punchOut.mutate()}>
          {t('member.punch.out')}
        </Button>
      </div>
    );
  if (data.reason === 'DONE_TODAY')
    return (
      <div className="pp-app-state" role="status">
        <span className="pp-app-state__dot" />
        <p>
          {t('app.punch.doneToday')}
          {data.todayVisit?.checkInAt && (
            <small>
              {t('app.punch.doneAt', {
                time: timeOf(data.todayVisit.checkInAt, lang),
              })}
            </small>
          )}
        </p>
        <QuickLogSheet open={logAfter} title={t('workoutLog.doneForToday')} xp={XP.workout} onClose={() => setLogAfter(false)} />
      </div>
    );
  if (!data.punchInAllowed)
    return data.reason ? (
      <div className="pp-app-state">
        <p>{t(`member.punch.reason.${data.reason}`)}</p>
      </div>
    ) : null;
  return (
    <>
      <SlideToConfirm label={t('app.punch.slide')} sub={branch} badge={`+${XP.visit} XP`} busy={punchIn.isPending} onConfirm={() => punchIn.mutate()} />
      {problem && (
        <div className="pp-app-state" role="alert">
          <p>
            {problem}
            <small>
              <QrcodeOutlined aria-hidden="true" /> {t('member.punch.scanInstead')}
            </small>
          </p>
        </div>
      )}
    </>
  );
};
