import { useEffect, useRef, useState } from 'react';
import { App, Button } from 'antd';
import { MobileOutlined, PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/state';
import { formatMinutes, formatNumber, isoToday, toDate } from '../../utils/format';
import { DEFAULT_GOALS, meKeys, useGoals, type DayLogDto, type WeightDto } from '../member/api';
import { ConsentSheet } from '../member/components/Consent';
import { sleepRange, toClock } from '../member/components/inputs';
import { useOnline } from '../member/hooks';
import { addDays, gameKeys, XP } from './game';
import { clock, SleepDial, toMinutesOfDay } from './parts';
import { QuickLogSheet } from '../workoutLog/QuickLogSheet';

type Day = DayLogDto;
type Draft = {
  steps: number | null;
  slept: number | null;
  woke: number | null;
  water: number;
  mood: number | null;
};

const MOODS = ['😫', '😕', '🙂', '😄', '🤩'];
const SAVE_DELAY = 700;

const draftOf = (day?: Day): Draft => ({
  steps: day?.steps ?? null,
  slept: day?.sleepStart ? toMinutesOfDay(toClock(day.sleepStart)) : null,
  woke: day?.sleepEnd ? toMinutesOfDay(toClock(day.sleepEnd)) : null,
  water: day?.waterGlasses ?? 0,
  mood: day?.mood ?? null,
});

/** PUT body: replaces steps, sleep, water and mood; null clears a value (13.2.8, D88). */
const bodyOf = (date: string, d: Draft) => ({
  steps: d.steps,
  ...(d.slept != null && d.woke != null ? sleepRange(date, clock(d.slept), clock(d.woke)) : { sleepStart: null, sleepEnd: null }),
  waterGlasses: d.water,
  mood: d.mood,
});

/**
 * Log (v3): everything by tapping, nothing to type. Water glasses, a sleep dial, a mood emoji,
 * steps from the phone or +1k chips, and weight with − / +. Each change saves by itself.
 */
export const LogScreen = () => {
  const { t, i18n } = useTranslation();
  const today = isoToday();
  const [date, setDate] = useState(today);
  // Today and the six days before it: the D18 edit window (D93)
  const days = [6, 5, 4, 3, 2, 1, 0].map((n) => addDays(today, -n));
  // Start scrolled to today (the newest pill is last)
  const pills = (el: HTMLDivElement | null) => {
    if (el) el.scrollLeft = el.scrollWidth;
  };
  const day = useQuery({
    queryKey: meKeys.day(date),
    queryFn: () => http.get<Day>('/me/logs/daily', { date }),
  });
  const goals = useGoals().data ?? DEFAULT_GOALS;
  const lang = i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN';
  const weekday = (iso: string) => (iso === today ? t('app.log.today') : new Intl.DateTimeFormat(lang, { weekday: 'short' }).format(toDate(iso)));

  return (
    <>
      <div className="pp-app-lt">
        <div>
          <small>{t('app.log.kicker')}</small>
          <h1>{t('app.log.title')}</h1>
        </div>
      </div>
      <div ref={pills} className="pp-app-days pp-app-days--scroll" role="group" aria-label={t('app.log.pickDay')}>
        {days.map((d) => (
          <button key={d} type="button" className="pp-app-day" aria-pressed={d === date} onClick={() => setDate(d)}>
            {weekday(d)}
            <b>{Number(d.slice(8))}</b>
          </button>
        ))}
      </div>
      {day.isLoading ? (
        <PageSkeleton variant="form" />
      ) : day.error || !day.data ? (
        <QueryError error={day.error} onRetry={() => void day.refetch()} />
      ) : (
        <LogCards key={date} date={date} day={day.data} goals={goals} />
      )}
    </>
  );
};

const LogCards = ({ date, day, goals }: { date: string; day: Day; goals: typeof DEFAULT_GOALS }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const online = useOnline();
  const [draft, setDraft] = useState<Draft>(() => draftOf(day));
  const [pop, setPop] = useState<{ id: number; text: string } | null>(null);
  const [consentRetry, setConsentRetry] = useState<(() => void) | null>(null);
  const timer = useRef<number>();
  const editable = day.editable !== false;

  const save = useMutation({
    mutationFn: (d: Draft) => http.put<Day>(`/me/logs/daily/${date}`, bodyOf(date, d)),
    onSuccess: (saved) => {
      client.setQueryData(meKeys.day(date), saved);
      void client.invalidateQueries({ queryKey: meKeys.home });
      void client.invalidateQueries({ queryKey: gameKeys.game });
      void client.invalidateQueries({ queryKey: ['me', 'progress'] });
    },
    onError: (error, d) => {
      const apiError = toApiError(error);
      if (apiError.code === 'CONSENT_REQUIRED') return setConsentRetry(() => () => save.mutate(d));
      void message.error(apiError.message ?? t('errors.generic'), 4);
    },
  });
  useEffect(() => () => window.clearTimeout(timer.current), []);

  /** Applies a change at once on screen and saves it shortly after (several taps make one save). */
  const change = (patch: Partial<Draft>, reward?: { xp: number; when: (d: Draft) => boolean }) => {
    if (!editable || !online) return;
    const next = { ...draft, ...patch };
    setDraft(next);
    if (reward && !reward.when(draft) && reward.when(next)) setPop({ id: Date.now(), text: `+${reward.xp} XP` });
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => save.mutate(next), SAVE_DELAY);
  };
  const waterHit = (d: Draft) => d.water >= goals.waterGoal;
  const sleepSet = (d: Draft) => d.slept != null && d.woke != null;
  const moodSet = (d: Draft) => d.mood != null;
  const slept = draft.slept ?? 23 * 60;
  const woke = draft.woke ?? 6 * 60;
  const sleepMinutes = (woke - slept + 1440) % 1440;

  return (
    <>
      {pop && (
        <div key={pop.id} className="pp-app-pop" role="status">
          {pop.text}
        </div>
      )}
      {!editable && <p className="pp-field__hint">{t('app.log.locked')}</p>}

      <WorkoutCard date={date} day={day} editable={editable && online} />

      <section className="pp-app-card" aria-labelledby="pp-app-water">
        <div className="pp-app-card__top">
          <span className="pp-app-ic pp-app-ic--water" aria-hidden="true">
            💧
          </span>
          <h2 id="pp-app-water">{t('app.log.water', { count: draft.water, goal: goals.waterGoal })}</h2>
          <span className="pp-app-xp">+{XP.water} XP</span>
        </div>
        <div className="pp-app-cups">
          <div className="pp-app-cups__row" role="group" aria-label={t('app.log.waterGlasses')}>
            {Array.from({ length: Math.max(goals.waterGoal, draft.water) }, (_, i) => (
              <button
                key={i}
                type="button"
                className="pp-app-cup"
                aria-pressed={i < draft.water}
                aria-label={t('app.log.glass', { count: i + 1 })}
                // Tapping the last full glass empties it
                onClick={() => change({ water: i + 1 === draft.water ? i : i + 1 }, { xp: XP.water, when: waterHit })}
              />
            ))}
          </div>
          <button
            type="button"
            className="pp-app-plus"
            aria-label={t('app.log.addGlass')}
            onClick={() => change({ water: Math.min(30, draft.water + 1) }, { xp: XP.water, when: waterHit })}
          >
            <PlusOutlined />
          </button>
        </div>
      </section>

      <section className="pp-app-card" aria-labelledby="pp-app-sleep">
        <div className="pp-app-card__top">
          <span className="pp-app-ic pp-app-ic--sleep" aria-hidden="true">
            🌙
          </span>
          <h2 id="pp-app-sleep">{t('app.log.sleep')}</h2>
          <span className="pp-app-xp">+{XP.sleep} XP</span>
        </div>
        <div className="pp-app-dialrow">
          <SleepDial
            slept={slept}
            woke={woke}
            labels={{
              slept: t('app.log.slept'),
              woke: t('app.log.woke'),
              format: (m) => clock(m),
            }}
            onChange={(s, w) => change({ slept: s, woke: w }, { xp: XP.sleep, when: sleepSet })}
          />
          <div className="pp-app-dialrow__info">
            <b>{formatMinutes(sleepMinutes)}</b>
            <small>
              {clock(slept)} → {clock(woke)}
            </small>
            {!sleepSet(draft) && <small>{t('app.log.dragHint')}</small>}
            {day.sleepFromPhone && (
              <small>
                <MobileOutlined aria-hidden="true" /> {t('app.log.fromPhone')}
              </small>
            )}
          </div>
        </div>
      </section>

      <section className="pp-app-card" aria-labelledby="pp-app-mood">
        <div className="pp-app-card__top">
          <h2 id="pp-app-mood">{t('app.log.mood')}</h2>
          <span className="pp-app-xp">+{XP.mood} XP</span>
        </div>
        <div className="pp-app-moods" role="group" aria-labelledby="pp-app-mood">
          {MOODS.map((emoji, i) => (
            <button
              key={emoji}
              type="button"
              className="pp-app-mood"
              aria-pressed={draft.mood === i + 1}
              aria-label={t(`app.log.moods.${i + 1}`)}
              onClick={() => change({ mood: draft.mood === i + 1 ? null : i + 1 }, { xp: XP.mood, when: moodSet })}
            >
              {emoji}
            </button>
          ))}
        </div>
      </section>

      <section className="pp-app-card" aria-labelledby="pp-app-steps">
        <div className="pp-app-card__top">
          <span className="pp-app-ic pp-app-ic--steps" aria-hidden="true">
            👟
          </span>
          <h2 id="pp-app-steps">{t('app.log.steps')}</h2>
          <span className="pp-app-xp">+{XP.steps} XP</span>
        </div>
        <div className="pp-app-row">
          <div>
            <b>{formatNumber(draft.steps ?? 0)}</b>
            <small>
              {day.stepsFromPhone
                ? t('app.log.stepsSynced', {
                    goal: formatNumber(goals.stepGoal),
                  })
                : t('app.log.stepsGoal', {
                    goal: formatNumber(goals.stepGoal),
                  })}
            </small>
          </div>
        </div>
        {!day.stepsFromPhone && (
          <div className="pp-app-chips" role="group" aria-label={t('app.log.addSteps')}>
            {[1000, 2000, 5000].map((n) => (
              <button
                key={n}
                type="button"
                className="pp-app-chip"
                onClick={() =>
                  change(
                    { steps: Math.min(100_000, (draft.steps ?? 0) + n) },
                    {
                      xp: XP.steps,
                      when: (d) => (d.steps ?? 0) >= goals.stepGoal,
                    },
                  )
                }
              >
                +{n / 1000}k
              </button>
            ))}
            {(draft.steps ?? 0) > 0 && (
              <button type="button" className="pp-app-chip" onClick={() => change({ steps: null })}>
                {t('app.log.clear')}
              </button>
            )}
          </div>
        )}
      </section>

      <Weight date={date} editable={editable && online} onConsent={(retry) => setConsentRetry(() => retry)} />

      <ConsentSheet open={consentRetry !== null} onClose={() => setConsentRetry(null)} onEnabled={() => consentRetry?.()} />
    </>
  );
};

/** Weight with − / + in 0.5 kg steps from the last value; Save adds it for the day. */
const Weight = ({ date, editable, onConsent }: { date: string; editable: boolean; onConsent: (retry: () => void) => void }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const weights = useQuery({
    queryKey: meKeys.weights,
    queryFn: () => http.get<WeightDto[]>('/me/weights'),
  });
  const last = weights.data?.[weights.data.length - 1];
  const [value, setValue] = useState<number | null>(null);
  const kg = value ?? last?.weightKg ?? 65;
  const save = useMutation({
    mutationFn: (weightKg: number) => http.post<WeightDto>('/me/weights', { date, weightKg }),
    onSuccess: () => {
      setValue(null);
      void message.success(t('app.log.weightSaved', { xp: XP.weight }), 2);
      void client.invalidateQueries({ queryKey: meKeys.weights });
      void client.invalidateQueries({ queryKey: gameKeys.game });
      void client.invalidateQueries({ queryKey: ['me', 'progress'] });
    },
    onError: (error, weightKg) => {
      const apiError = toApiError(error);
      if (apiError.code === 'CONSENT_REQUIRED') return onConsent(() => save.mutate(weightKg));
      void message.error(apiError.message ?? t('errors.generic'), 4);
    },
  });
  const step = (delta: number) => setValue(Math.round(Math.min(300, Math.max(20, kg + delta)) * 10) / 10);
  return (
    <section className="pp-app-card" aria-labelledby="pp-app-weight">
      <div className="pp-app-card__top">
        <span className="pp-app-ic pp-app-ic--weight" aria-hidden="true">
          ⚖️
        </span>
        <h2 id="pp-app-weight">{t('app.log.weight')}</h2>
        <span className="pp-app-xp">+{XP.weight} XP</span>
      </div>
      <div className="pp-app-stepper">
        <button type="button" aria-label={t('app.log.less')} disabled={!editable} onClick={() => step(-0.5)}>
          −
        </button>
        <output aria-live="polite">
          <b>
            {formatNumber(kg, {
              minimumFractionDigits: 1,
              maximumFractionDigits: 1,
            })}
          </b>
          <small>
            {last
              ? t('app.log.weightLast', {
                  value: formatNumber(last.weightKg, {
                    maximumFractionDigits: 1,
                  }),
                })
              : t('app.log.kg')}
          </small>
        </output>
        <button type="button" aria-label={t('app.log.more')} disabled={!editable} onClick={() => step(0.5)}>
          +
        </button>
      </div>
      {value !== null && (
        <Button type="primary" size="large" block loading={save.isPending} onClick={() => save.mutate(kg)}>
          {t('app.log.saveWeight')}
        </Button>
      )}
    </section>
  );
};

// bodyParts on a workout (D91) is newer than the generated API types
/** The day's workouts and the quick log (D94): body parts, time and effort in three taps. */
const WorkoutCard = ({ date, day, editable }: { date: string; day: Day; editable: boolean }) => {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const sessions = day.workouts ?? [];
  return (
    <section className="pp-app-card" aria-labelledby="pp-app-workout">
      <div className="pp-app-card__top">
        <span className="pp-app-ic pp-app-ic--weight" aria-hidden="true">
          🏋️
        </span>
        <h2 id="pp-app-workout">{t('app.log.workout')}</h2>
        <span className="pp-app-xp">+{XP.workout} XP</span>
      </div>
      {sessions.length > 0 && (
        <ul className="pp-app-sessions">
          {sessions.map((w) => (
            <li key={w.id}>
              <b>{((w as typeof w & { bodyParts?: string[] }).bodyParts ?? []).map((p) => t(`workoutLog.part.${p}`)).join(', ') || w.workoutTypeName}</b>
              <small>{t('workoutLog.min', { count: w.durationMinutes ?? 0 })}</small>
            </li>
          ))}
        </ul>
      )}
      <Button type="primary" size="large" block disabled={!editable} onClick={() => setOpen(true)}>
        {sessions.length ? t('app.log.addSession') : t('workoutLog.cardToday')}
      </Button>
      <QuickLogSheet open={open} date={date} xp={XP.workout} onClose={() => setOpen(false)} />
    </section>
  );
};
