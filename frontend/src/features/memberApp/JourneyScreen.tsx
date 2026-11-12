import { Link, useSearchParams } from 'react-router-dom';
import { CheckOutlined, LockOutlined, ThunderboltFilled, TrophyFilled } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/state';
import { DietView } from '../../components/plans/FitPlanView';
import { formatDay, formatNumber, isoToday } from '../../utils/format';
import { addDays, useCompletion, useGame, usePlans, workoutPlan, XP } from './game';
import { Pulsy } from './parts';

const XS = [150, 46, 170, 64, 190, 56, 160, 70];
const GAP = 132;

/**
 * Journey (v3): this round of the coach's plan as a path, Duolingo style. Done days are green,
 * today glows and starts the workout, later days are locked; the round ends at the trophy. A
 * Workout | Diet switch shows the diet plan when the coach gave one (D93).
 */
export const JourneyScreen = () => {
  const { t } = useTranslation();
  const plans = usePlans();
  const plan = workoutPlan(plans.data);
  const completion = useCompletion(!!plan);
  const streak = useGame().data?.streakDays;
  const [params, setParams] = useSearchParams();

  if (plans.isLoading) return <PageSkeleton variant="detail" />;
  if (plans.error) return <QueryError error={plans.error} onRetry={() => void plans.refetch()} />;

  const header = (
    <div className="pp-app-lt">
      <div>
        <small>{plan ? t('app.journey.kicker', { name: plan.name }) : t('app.journey.kickerNone')}</small>
        <h1>{t('app.journey.title')}</h1>
      </div>
      {streak != null && (
        <span className="pp-app-streak" role="img" aria-label={t('app.streak', { count: streak })}>
          🔥 {formatNumber(streak)}
        </span>
      )}
    </div>
  );
  const today = isoToday();
  const diet = plans.data?.find((p) => p.kind === 'DIET' && (p.diet?.meals?.length ?? 0) > 0);
  const view = diet && (params.get('view') === 'diet' || !plan) ? 'diet' : 'workout';
  const switcher = diet && plan && (
    <div className="pp-app-days" role="group" aria-label={t('app.journey.view')}>
      {(['workout', 'diet'] as const).map((v) => (
        <button key={v} type="button" className="pp-app-day pp-app-seg" aria-pressed={view === v} onClick={() => setParams(v === 'diet' ? { view: 'diet' } : {}, { replace: true })}>
          <b>{t(`app.journey.${v}`)}</b>
        </button>
      ))}
    </div>
  );
  if (view === 'diet' && diet)
    return (
      <>
        {header}
        {switcher}
        <section className="pp-app-card" aria-label={t('app.journey.diet')}>
          <DietView diet={diet.diet} />
        </section>
      </>
    );
  // Given but not started yet (the start date is ahead): say when instead of "no plan"
  if (plan && plan.todayDay == null && plan.startDate && plan.startDate > today)
    return (
      <>
        {header}
        {switcher}
        <div className="pp-app-card" style={{ alignItems: 'center', textAlign: 'center' }}>
          <Pulsy size={72} />
          <h2 style={{ margin: 0 }}>{t('app.journey.startsOn', { date: formatDay(plan.startDate) })}</h2>
          <p className="pp-muted" style={{ margin: 0 }}>
            {t('app.journey.startsHint', { count: plan.workout?.days?.length ?? 0 })}
          </p>
        </div>
      </>
    );
  if (!plan || plan.todayDay == null)
    return (
      <>
        {header}
        {switcher}
        <div className="pp-app-card" style={{ alignItems: 'center', textAlign: 'center' }}>
          <Pulsy size={72} />
          <h2 style={{ margin: 0 }}>{t('app.journey.noPlan')}</h2>
          <p className="pp-muted" style={{ margin: 0 }}>
            {t('app.journey.noPlanHint')}
          </p>
        </div>
      </>
    );

  const done = new Set(completion.data?.doneDates ?? []);
  const days = plan.workout!.days;
  const nodes = days.map((d, i) => {
    const date = addDays(today, i - plan.todayDay!);
    const isToday = i === plan.todayDay;
    const status = isToday ? (plan.doneToday ? 'done' : 'now') : date < today ? (done.has(date) ? 'done' : 'missed') : 'lock';
    return { i, name: d.name, date, status, ahead: i - plan.todayDay! };
  });
  const x = (i: number) => XS[i % XS.length]!;
  const y = (i: number) => i * GAP + 16;
  const height = (nodes.length + 1) * GAP + 40;
  const centers = [...nodes.map((n) => [x(n.i) + 37, y(n.i) + 37]), [x(nodes.length) + 37, y(nodes.length) + 37]];
  const path = centers.map(([cx, cy], i) => `${i ? 'L' : 'M'}${cx} ${cy}`).join(' ');

  return (
    <>
      {header}
      {switcher}
      <ol className="pp-app-journey" style={{ height, listStyle: 'none', margin: 0, padding: 0 }} aria-label={t('app.journey.title')}>
        <svg className="pp-app-journey__path" width="100%" height={height} aria-hidden="true">
          <path d={path} fill="none" stroke="var(--pp-border)" strokeWidth={14} strokeLinecap="round" strokeLinejoin="round" strokeDasharray="2 22" />
        </svg>
        {nodes.map((n) => {
          const sub =
            n.status === 'done'
              ? `+${XP.workout} XP`
              : n.status === 'missed'
                ? t('app.journey.missed')
                : n.status === 'lock'
                  ? n.ahead === 1
                    ? t('app.journey.tomorrow')
                    : t('app.journey.inDays', { count: n.ahead })
                  : '';
          const size = n.status === 'now' ? 90 : 74;
          const left = x(n.i) - (n.status === 'now' ? 8 : 0);
          const label = t('app.journey.day', { day: n.i + 1, name: n.name });
          return (
            <li key={n.i}>
              {n.status === 'now' ? (
                <>
                  <span className="pp-app-pop-start" style={{ left: left + size / 2, top: y(n.i) - 50 }} aria-hidden="true">
                    {t('app.journey.start', { day: n.i + 1 })}
                  </span>
                  <Link
                    to="/app/workout"
                    className="pp-app-node pp-app-node--now"
                    style={{ left, top: y(n.i) }}
                    aria-label={t('app.journey.startLabel', { label })}
                  >
                    <ThunderboltFilled />
                  </Link>
                </>
              ) : (
                <span
                  className={`pp-app-node pp-app-node--${n.status === 'done' ? 'done' : 'lock'}`}
                  style={{ left, top: y(n.i) }}
                  role="img"
                  aria-label={`${label}: ${t(`app.journey.status.${n.status}`)}`}
                >
                  {n.status === 'done' ? <CheckOutlined /> : n.status === 'missed' ? '✕' : <LockOutlined />}
                </span>
              )}
              {n.status !== 'now' && (
                <span className="pp-app-node__label" style={{ left: left + size / 2 - 66, top: y(n.i) + size + 8 }} aria-hidden="true">
                  {label}
                  {sub && <small>{sub}</small>}
                </span>
              )}
            </li>
          );
        })}
        <li>
          <span className="pp-app-node pp-app-node--goal" style={{ left: x(nodes.length), top: y(nodes.length) }} role="img" aria-label={t('app.journey.goal')}>
            <TrophyFilled />
          </span>
          <span
            className="pp-app-node__label"
            style={{
              left: x(nodes.length) + 37 - 66,
              top: y(nodes.length) + 82,
            }}
            aria-hidden="true"
          >
            {t('app.journey.goal')}
            <small>{t('app.journey.goalHint', { count: days.length })}</small>
          </span>
        </li>
      </ol>
    </>
  );
};
