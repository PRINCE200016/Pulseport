import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { CheckOutlined, CloseOutlined, PauseOutlined, CaretRightOutlined } from '@ant-design/icons';
import { useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/state';
import { formatNumber, isoToday } from '../../utils/format';
import { readFlag, writeFlag } from '../member/storage';
import { gameKeys, usePlans, workoutPlan, XP, type MemberPlan } from './game';
import { Rings } from './parts';
import { useSuggest } from '../workoutLog/api';
import { QuickLogSheet, type PrefillExercise } from '../workoutLog/QuickLogSheet';

/** Sets ticked and weights chosen during today's workout stay on this phone only (not sent). */
type Progress = { exercise: number; sets: number[]; kg: number[] };
const storageKey = (date: string) => `pp-workout-${date}`;
const load = (date: string, count: number): Progress => {
  try {
    const saved = JSON.parse(readFlag('session', storageKey(date)) ?? 'null') as Progress | null;
    if (saved && saved.sets.length === count) return saved;
  } catch {
    // a broken entry starts the workout again
  }
  return { exercise: 0, sets: Array(count).fill(0), kg: Array(count).fill(10) };
};

const Lifter = () => (
  <svg className="pp-app-player__fig" viewBox="0 0 230 260" aria-hidden="true">
    <g fill="none" stroke="rgba(255,255,255,.95)" strokeLinecap="round" strokeLinejoin="round">
      <circle cx="120" cy="92" r="20" fill="rgba(255,255,255,.95)" stroke="none" />
      <path d="M120 114v70" strokeWidth={22} />
      <path d="M120 184l-22 66M120 184l22 66" strokeWidth={18} />
      <path d="M106 126l-34-20-6-44M134 126l34-20 6-44" strokeWidth={14} />
      <path d="M40 60h160" strokeWidth={8} />
      <rect x="30" y="40" width="16" height="40" rx="5" fill="rgba(255,255,255,.95)" stroke="none" />
      <rect x="194" y="40" width="16" height="40" rx="5" fill="rgba(255,255,255,.95)" stroke="none" />
    </g>
  </svg>
);

/** /app/workout (v3): today's workout one exercise at a time, tap sets done, rest timer, finish = workout done. */
export const WorkoutPlayer = () => {
  const plans = usePlans();
  const plan = workoutPlan(plans.data);
  if (plans.isLoading) return <PageSkeleton variant="detail" />;
  if (plans.error) return <QueryError error={plans.error} onRetry={() => void plans.refetch()} />;
  if (!plan || plan.todayDay == null) return <NoWorkout />;
  return <Player plan={plan} />;
};

const NoWorkout = () => {
  const { t } = useTranslation();
  return (
    <div className="pp-app-success">
      <h1>{t('app.journey.noPlan')}</h1>
      <p>{t('app.journey.noPlanHint')}</p>
      <Link to="/app" className="pp-app-big">
        {t('app.player.backHome')}
      </Link>
    </div>
  );
};

const Player = ({ plan }: { plan: MemberPlan }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const client = useQueryClient();
  const date = isoToday();
  const day = plan.workout!.days[plan.todayDay!]!;
  const exercises = day.exercises;
  const [p, setP] = useState<Progress>(() => load(date, exercises.length));
  const [rest, setRest] = useState(0);
  const [paused, setPaused] = useState(false);
  useEffect(() => writeFlag('session', storageKey(date), JSON.stringify(p)), [date, p]);
  useEffect(() => {
    if (rest <= 0 || paused) return;
    const timer = window.setTimeout(() => setRest((r) => r - 1), 1000);
    return () => window.clearTimeout(timer);
  }, [rest, paused]);

  // Finish opens the quick log with what was done here (D94): sets, reps and kg are saved, not lost
  const [logging, setLogging] = useState(false);
  const suggest = useSuggest(date);
  const idByName = new Map((suggest.data?.planExercises ?? []).filter((e) => e.exerciseId != null).map((e) => [e.name, e.exerciseId!]));
  const prefill: PrefillExercise[] = exercises
    .map((e, i) => ({ exerciseId: idByName.get(e.name) ?? null, name: e.name, sets: p.sets[i] ?? 0, reps: parseInt(e.reps, 10) || null, weightKg: p.kg[i] ?? null }))
    .filter((e) => (e.sets ?? 0) > 0);
  const finished = () => {
    writeFlag('session', storageKey(date), '');
    void client.invalidateQueries({ queryKey: gameKeys.plans });
    void client.invalidateQueries({ queryKey: gameKeys.game });
    navigate('/app', { replace: true });
  };

  const index = Math.min(p.exercise, exercises.length - 1);
  const ex = exercises[index]!;
  const done = p.sets[index] ?? 0;
  const allDone = exercises.every((e, i) => (p.sets[i] ?? 0) >= e.sets);
  const update = (patch: (old: Progress) => Progress) => setP((old) => patch(old));
  const tickSet = (n: number) => {
    // Tapping a done set undoes it and the ones after it
    update((old) => {
      const sets = [...old.sets];
      sets[index] = n < (sets[index] ?? 0) ? n : n + 1;
      return { ...old, sets };
    });
    if (n >= done) setRest(ex.restSeconds ?? 60);
  };
  const next = () => {
    setRest(0);
    if (done < ex.sets) return tickSet(done);
    if (index < exercises.length - 1) update((old) => ({ ...old, exercise: index + 1 }));
  };
  const kg = p.kg[index] ?? 10;
  const setKg = (delta: number) =>
    update((old) => {
      const list = [...old.kg];
      list[index] = Math.max(0, Math.min(300, (list[index] ?? 10) + delta));
      return { ...old, kg: list };
    });
  const restTotal = ex.restSeconds ?? 60;

  return (
    <div className="pp-app-player">
      <div className="pp-app-player__top">
        <div className="pp-app-player__bar">
          <Link to="/app" className="pp-app-glass" aria-label={t('app.player.close')}>
            <CloseOutlined />
          </Link>
          <div
            className="pp-app-player__prog"
            role="progressbar"
            aria-valuemin={0}
            aria-valuemax={exercises.length}
            aria-valuenow={index + 1}
            aria-label={t('app.player.progress')}
          >
            {exercises.map((e, i) => (
              <span key={e.name + i} className={(p.sets[i] ?? 0) >= e.sets ? 'is-done' : undefined} />
            ))}
          </div>
        </div>
        <Lifter />
        <h1>{ex.name}</h1>
        <p>
          {t('app.player.of', { n: index + 1, total: exercises.length })} · {t('app.player.reps', { reps: ex.reps })}
        </p>
      </div>
      <div className="pp-app-player__sheet">
        <div className="pp-app-sets" role="group" aria-label={t('app.player.sets')}>
          {Array.from({ length: ex.sets }, (_, n) => (
            <button key={n} type="button" className={`pp-app-set${n === done ? ' pp-app-set--now' : ''}`} aria-pressed={n < done} onClick={() => tickSet(n)}>
              {t('app.player.set', { n: n + 1 })}
              <b>{n < done ? '✓' : ex.reps}</b>
            </button>
          ))}
        </div>
        {rest > 0 && (
          <div className="pp-app-rest" role="timer" aria-live="off">
            <Rings size={64} rings={[['#F97316', rest / restTotal]]}>
              <text x="32" y="37" textAnchor="middle" fontSize="14" fontWeight={800} fill="var(--pp-text)">
                {Math.floor(rest / 60)}:{String(rest % 60).padStart(2, '0')}
              </text>
            </Rings>
            <div>
              <b>{t('app.player.rest')}</b>
              <small>{t('app.player.restHint', { s: rest })}</small>
            </div>
            <button
              type="button"
              className="pp-app-round"
              aria-label={paused ? t('app.player.resume') : t('app.player.pause')}
              onClick={() => setPaused((v) => !v)}
            >
              {paused ? <CaretRightOutlined /> : <PauseOutlined />}
            </button>
          </div>
        )}
        <div className="pp-app-chips" role="group" aria-label={t('app.player.weight')} style={{ justifyContent: 'center' }}>
          <button type="button" className="pp-app-chip" onClick={() => setKg(-2)}>
            − 2 kg
          </button>
          <span className="pp-app-chip" aria-pressed="true" aria-live="polite">
            {formatNumber(kg)} kg
          </span>
          <button type="button" className="pp-app-chip" onClick={() => setKg(2)}>
            + 2 kg
          </button>
        </div>
        {allDone ? (
          <button type="button" className="pp-app-big pp-app-big--green" onClick={() => setLogging(true)}>
            <CheckOutlined /> {t('app.player.finish', { xp: XP.workout })}
          </button>
        ) : (
          <button type="button" className="pp-app-big" onClick={next}>
            <CheckOutlined /> {done < ex.sets ? t('app.player.setDone', { n: done + 1 }) : t('app.player.nextExercise')}
          </button>
        )}
        {index < exercises.length - 1 && (
          <div className="pp-app-next">
            <ul>
              {exercises.slice(index + 1, index + 3).map((e) => (
                <li key={e.name}>
                  {e.name}
                  <small>
                    {e.sets} × {e.reps}
                  </small>
                </li>
              ))}
            </ul>
          </div>
        )}
      </div>
      <QuickLogSheet open={logging} date={date} prefill={prefill} planDone xp={XP.workout} onClose={() => setLogging(false)} onSaved={finished} />
    </div>
  );
};
