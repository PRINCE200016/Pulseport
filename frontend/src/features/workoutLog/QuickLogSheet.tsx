import { useEffect, useMemo, useState } from 'react';
import { App, Button, Switch } from 'antd';
import { CheckOutlined, DownOutlined, MinusOutlined, PlusOutlined, UpOutlined } from '@ant-design/icons';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { toApiError } from '../../api/errors';
import { Sheet } from '../../components/Sheet';
import { formatDay, isoToday } from '../../utils/format';
import { meKeys } from '../member/api';
import {
  BODY_PARTS,
  PART_ICON,
  readDrafts,
  useBalance,
  useExercises,
  useSuggest,
  workoutKeys,
  writeDrafts,
  type BodyPart,
  type QuickLogRequest,
  type WorkoutSuggest,
} from './api';
import './i18n';
import './workoutLog.css';

const DURATIONS = [30, 45, 60, 90];
const EFFORT = ['😌', '🙂', '😅', '😤', '🥵'];

/** One exercise row in "Add details": ticked rows are sent; sets, reps and kg by − / +. */
type Detail = { key: string; exerciseId: number | null; name: string; on: boolean; sets: number; reps: number; kg: number | null };
export type PrefillExercise = { exerciseId?: number | null; name: string; sets?: number | null; reps?: number | null; weightKg?: number | null };

const repsOf = (reps?: string | number | null) => {
  const n = typeof reps === 'number' ? reps : parseInt(String(reps ?? ''), 10);
  return Number.isFinite(n) && n > 0 ? Math.min(100, n) : 10;
};
const nearestChip = (minutes?: number | null) => (minutes == null ? 45 : minutes);

/** The day's suggestion turned into detail rows (plan exercises first). */
const detailsFrom = (suggest?: WorkoutSuggest, prefill?: PrefillExercise[]): Detail[] =>
  (prefill ?? suggest?.planExercises ?? []).map((e, i) => {
    const p = e as PrefillExercise & { reps?: string | number | null };
    return {
      key: `${p.exerciseId ?? 'x'}-${i}`,
      exerciseId: p.exerciseId ?? null,
      name: p.name,
      on: true,
      sets: Math.min(20, Math.max(1, p.sets ?? 3)),
      reps: repsOf(p.reps),
      kg: p.weightKg ?? null,
    };
  });

/** Sends saved drafts again (after a bad network); returns how many were sent. */
export const sendDrafts = async () => {
  const drafts = readDrafts();
  let sent = 0;
  for (const d of drafts) {
    try {
      await http.post('/me/workouts', d);
      sent += 1;
      writeDrafts(readDrafts().filter((x) => JSON.stringify(x) !== JSON.stringify(d)));
    } catch (error) {
      if (toApiError(error).code !== 'NETWORK_ERROR' && toApiError(error).code !== 'OFFLINE') {
        // The server refused it (e.g. the day is outside the window): drop it, it can never succeed
        writeDrafts(readDrafts().filter((x) => JSON.stringify(x) !== JSON.stringify(d)));
      }
    }
  }
  return sent;
};

/** Mount once in the member shells: retries unsent quick logs on start and when the phone is back online. */
export const WorkoutDraftSync = () => {
  const client = useQueryClient();
  useEffect(() => {
    const run = () =>
      void sendDrafts().then((sent) => {
        if (sent) void client.invalidateQueries({ queryKey: ['me'] });
      });
    run();
    window.addEventListener('online', run);
    return () => window.removeEventListener('online', run);
  }, [client]);
  return null;
};

/**
 * Post-workout quick log (D94): body parts, duration and effort in one sheet, prefilled from the
 * day's suggestion, Save. Details (exercises with sets, reps and kg) are optional. Under 20 s.
 */
export const QuickLogSheet = ({
  open,
  onClose,
  date = isoToday(),
  prefill,
  planDone: planDoneDefault,
  xp,
  onSaved,
  title,
}: {
  open: boolean;
  /** e.g. "Done for today? Log your workout" after a punch-out */
  title?: string;
  onClose: () => void;
  date?: string;
  /** Exercises from the guided player (Finish), so its sets and kg are not lost. */
  prefill?: PrefillExercise[];
  planDone?: boolean;
  /** XP shown in the saved toast (the app UI); the website shows none. */
  xp?: number;
  onSaved?: () => void;
}) => {
  const { t } = useTranslation();
  const suggest = useSuggest(date, open);
  return (
    <Sheet open={open} onClose={onClose} title={title ?? (date === isoToday() ? t('workoutLog.titleToday') : t('workoutLog.titleDay', { date: formatDay(date) }))}>
      {open && suggest.isFetched && (
        <QuickLogForm key={`${date}-${suggest.dataUpdatedAt}`} date={date} suggest={suggest.data} prefill={prefill} planDoneDefault={planDoneDefault} xp={xp} onDone={() => {
          onSaved?.();
          onClose();
        }} />
      )}
    </Sheet>
  );
};

const QuickLogForm = ({
  date,
  suggest,
  prefill,
  planDoneDefault,
  xp,
  onDone,
}: {
  date: string;
  suggest?: WorkoutSuggest;
  prefill?: PrefillExercise[];
  planDoneDefault?: boolean;
  xp?: number;
  onDone: () => void;
}) => {
  const { t, i18n } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const balance = useBalance(30);
  const hasPlan = (suggest?.planExercises?.length ?? 0) > 0 || suggest?.suggestedFrom === 'PLAN';
  const [parts, setParts] = useState<BodyPart[]>(suggest?.suggestedParts ?? []);
  const [minutes, setMinutes] = useState(nearestChip(suggest?.durationMinutes));
  const [custom, setCustom] = useState(!DURATIONS.includes(nearestChip(suggest?.durationMinutes)));
  const [effort, setEffort] = useState<number | null>(null);
  const [planDone, setPlanDone] = useState(planDoneDefault ?? hasPlan);
  const [showDetails, setShowDetails] = useState(!!prefill?.length);
  const [details, setDetails] = useState<Detail[]>(() => detailsFrom(suggest, prefill));
  const [addPart, setAddPart] = useState<BodyPart | null>(null);
  const catalogue = useExercises(addPart);
  const hi = i18n.resolvedLanguage === 'hi';
  const last = useMemo(() => new Map((suggest?.lastByExercise ?? []).map((l) => [l.exerciseId, l])), [suggest]);

  const toggle = (p: BodyPart) => setParts((old) => (old.includes(p) ? old.filter((x) => x !== p) : [...old, p]));
  const patch = (key: string, change: Partial<Detail>) => setDetails((old) => old.map((d) => (d.key === key ? { ...d, ...change } : d)));

  /** "Legs: 12 days since last time" from the 30-day balance read before saving. */
  const insight = () => {
    const part = parts[0] ?? details.find((d) => d.on)?.name;
    if (!part || !BODY_PARTS.includes(part as BodyPart)) return null;
    const b = balance.data?.parts?.find((x) => x.bodyPart === part);
    const name = t(`workoutLog.part.${part}`);
    return b?.daysSince != null ? t('workoutLog.insightSince', { part: name, count: b.daysSince }) : t('workoutLog.insightFirst', { part: name });
  };

  const body = (): QuickLogRequest => {
    const exercises = showDetails
      ? details
          .filter((d) => d.on && d.exerciseId != null)
          .map((d) => ({ exerciseId: d.exerciseId!, sets: d.sets, reps: d.reps, ...(d.kg != null ? { weightKg: d.kg } : {}) }))
      : [];
    return {
      date,
      durationMinutes: minutes,
      ...(parts.length ? { bodyParts: parts } : {}),
      ...(effort ? { effort } : {}),
      ...(exercises.length ? { exercises } : {}),
      ...(hasPlan ? { planDone } : {}),
    };
  };
  const done = (offline: boolean) => {
    const line = insight();
    if (offline) void message.info(t('workoutLog.savedOffline'), 4);
    else void message.success([xp ? `+${xp} XP · ` : '', t('workoutLog.saved'), line ? ` ${line}` : ''].join(''), 4);
    void client.invalidateQueries({ queryKey: ['me'] });
    void client.invalidateQueries({ queryKey: meKeys.day(date) });
    void client.invalidateQueries({ queryKey: workoutKeys.suggest(date) });
    onDone();
  };
  const save = useMutation({
    mutationFn: (req: QuickLogRequest) => http.post('/me/workouts', req),
    onSuccess: () => done(false),
    onError: (error, req) => {
      const e = toApiError(error);
      // A bad network keeps the log on the phone and sends it later (WorkoutDraftSync)
      if (e.code === 'NETWORK_ERROR' || e.code === 'OFFLINE') {
        writeDrafts([...readDrafts(), req]);
        return done(true);
      }
      void message.error(e.message ?? t('errors.generic'), 5);
    },
  });

  return (
    <div className="pp-qlog">
      {suggest?.alreadyLogged != null && <p className="pp-qlog__note">{t('workoutLog.alreadyLogged')}</p>}

      <section aria-labelledby="pp-qlog-parts">
        <h3 id="pp-qlog-parts" className="pp-qlog__label">
          {t('workoutLog.parts')}
          {suggest?.suggestedFrom && <small>{t(`workoutLog.from.${suggest.suggestedFrom}`)}</small>}
        </h3>
        <div className="pp-qlog__parts" role="group" aria-labelledby="pp-qlog-parts">
          {BODY_PARTS.map((p) => (
            <button key={p} type="button" className="pp-qlog__part" aria-pressed={parts.includes(p)} onClick={() => toggle(p)}>
              <span aria-hidden="true">{PART_ICON[p]}</span>
              {t(`workoutLog.part.${p}`)}
            </button>
          ))}
        </div>
      </section>

      <section aria-labelledby="pp-qlog-time">
        <h3 id="pp-qlog-time" className="pp-qlog__label">
          {t('workoutLog.duration')}
          {suggest?.durationMinutes != null && <small>{t('workoutLog.fromVisit')}</small>}
        </h3>
        <div className="pp-qlog__chips" role="group" aria-labelledby="pp-qlog-time">
          {DURATIONS.map((m) => (
            <button
              key={m}
              type="button"
              className="pp-qlog__chip"
              aria-pressed={!custom && minutes === m}
              onClick={() => {
                setCustom(false);
                setMinutes(m);
              }}
            >
              {t('workoutLog.min', { count: m })}
            </button>
          ))}
          <button type="button" className="pp-qlog__chip" aria-pressed={custom} onClick={() => setCustom(true)}>
            {t('workoutLog.other')}
          </button>
        </div>
        {custom && (
          <div className="pp-qlog__stepper">
            <button type="button" aria-label={t('workoutLog.less5')} onClick={() => setMinutes((m) => Math.max(5, m - 5))}>
              <MinusOutlined />
            </button>
            <output aria-live="polite">{t('workoutLog.min', { count: minutes })}</output>
            <button type="button" aria-label={t('workoutLog.more5')} onClick={() => setMinutes((m) => Math.min(600, m + 5))}>
              <PlusOutlined />
            </button>
          </div>
        )}
      </section>

      <section aria-labelledby="pp-qlog-effort">
        <h3 id="pp-qlog-effort" className="pp-qlog__label">
          {t('workoutLog.effort')}
          {effort && <small>{t(`workoutLog.efforts.${effort}`)}</small>}
        </h3>
        <div className="pp-qlog__faces" role="group" aria-labelledby="pp-qlog-effort">
          {EFFORT.map((face, i) => (
            <button key={face} type="button" className="pp-qlog__face" aria-pressed={effort === i + 1} aria-label={t(`workoutLog.efforts.${i + 1}`)} onClick={() => setEffort(effort === i + 1 ? null : i + 1)}>
              {face}
            </button>
          ))}
        </div>
      </section>

      {hasPlan && (
        <label className="pp-qlog__plan">
          <span>{t('workoutLog.followedPlan')}</span>
          <Switch checked={planDone} onChange={setPlanDone} />
        </label>
      )}

      <button type="button" className="pp-qlog__more" aria-expanded={showDetails} onClick={() => setShowDetails((v) => !v)}>
        {showDetails ? <UpOutlined /> : <DownOutlined />} {t('workoutLog.details')} <small>{t('workoutLog.optional')}</small>
      </button>
      {showDetails && (
        <section className="pp-qlog__details" aria-label={t('workoutLog.details')}>
          {!details.length && <p className="pp-qlog__note">{t('workoutLog.noExercises')}</p>}
          <ul>
            {details.map((d) => {
              const prev = d.exerciseId != null ? last.get(d.exerciseId) : undefined;
              const step = (field: 'sets' | 'reps' | 'kg', delta: number, min: number, max: number) =>
                patch(d.key, { [field]: Math.round(Math.min(max, Math.max(min, (d[field] ?? 0) + delta)) * 10) / 10 } as Partial<Detail>);
              return (
                <li key={d.key} className="pp-qlog__ex">
                  <label className="pp-qlog__ex-head">
                    <input type="checkbox" checked={d.on} onChange={(e) => patch(d.key, { on: e.target.checked })} />
                    <b>{d.name}</b>
                    {prev && (
                      <button type="button" className="pp-qlog__same" onClick={() => patch(d.key, { on: true, sets: prev.sets ?? d.sets, reps: prev.reps ?? d.reps, kg: prev.weightKg ?? d.kg })}>
                        {t('workoutLog.same')}
                      </button>
                    )}
                  </label>
                  {d.on && (
                    <div className="pp-qlog__ex-steps">
                      {(
                        [
                          ['sets', 1, 1, 20, d.sets],
                          ['reps', 1, 1, 100, d.reps],
                          ['kg', 2.5, 0, 500, d.kg ?? 0],
                        ] as const
                      ).map(([field, delta, min, max, value]) => (
                        <div key={field} className="pp-qlog__mini" role="group" aria-label={t(`workoutLog.${field}`)}>
                          <button type="button" aria-label={t('workoutLog.lessOf', { what: t(`workoutLog.${field}`) })} onClick={() => step(field, -delta, min, max)}>
                            −
                          </button>
                          <span>
                            <b>{value}</b>
                            <small>{t(`workoutLog.${field}`)}</small>
                          </span>
                          <button type="button" aria-label={t('workoutLog.moreOf', { what: t(`workoutLog.${field}`) })} onClick={() => step(field, delta, min, max)}>
                            +
                          </button>
                        </div>
                      ))}
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
          <h3 className="pp-qlog__label">{t('workoutLog.addExercise')}</h3>
          <div className="pp-qlog__chips" role="group" aria-label={t('workoutLog.addExercise')}>
            {BODY_PARTS.map((p) => (
              <button key={p} type="button" className="pp-qlog__chip pp-qlog__chip--sm" aria-pressed={addPart === p} onClick={() => setAddPart(addPart === p ? null : p)}>
                {PART_ICON[p]} {t(`workoutLog.part.${p}`)}
              </button>
            ))}
          </div>
          {addPart && (
            <ul className="pp-qlog__catalogue">
              {(catalogue.data ?? []).map((e) => (
                <li key={e.id}>
                  <button
                    type="button"
                    disabled={details.some((d) => d.exerciseId === e.id)}
                    onClick={() => {
                      const prev = last.get(e.id);
                      setDetails((old) => [...old, { key: `${e.id}-${old.length}`, exerciseId: e.id ?? null, name: (hi && e.nameHi) || e.name || '', on: true, sets: prev?.sets ?? 3, reps: prev?.reps ?? 10, kg: prev?.weightKg ?? null }]);
                    }}
                  >
                    <PlusOutlined /> {(hi && e.nameHi) || e.name}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}

      <Button type="primary" size="large" block icon={<CheckOutlined />} loading={save.isPending} onClick={() => save.mutate(body())} className="pp-qlog__save">
        {t('workoutLog.save')}
      </Button>
    </div>
  );
};
