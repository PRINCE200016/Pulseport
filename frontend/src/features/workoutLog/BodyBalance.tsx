import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { PART_ICON, useBalance, workoutKeys, type BodyPart, type WorkoutBalance } from './api';
import './i18n';
import './workoutLog.css';

const MIN_SESSIONS = 3;
const FOCUS_KEY = { MISSED: 'workoutBalance.focus.missed', LEGS_BEHIND: 'workoutBalance.focus.legsBehind', LEAST_TRAINED: 'workoutBalance.focus.leastTrained' } as const;

/**
 * "Body balance" (D95): how the last 7 or 30 days of logged workouts spread over the body parts,
 * the parts missed and what to train next. Suggestions stay hidden until 3 sessions are logged.
 * `memberId` shows a member's balance to staff (read-only, the same card).
 */
export const BodyBalanceCard = ({ memberId }: { memberId?: number | string }) => {
  const { t } = useTranslation();
  const [days, setDays] = useState<7 | 30>(30);
  const own = useBalance(days, memberId == null);
  const staff = useQuery({
    queryKey: workoutKeys.staffBalance(memberId ?? '', days),
    queryFn: () => http.get<WorkoutBalance>(`/manage/members/${memberId}/workouts/balance`, { days }),
    enabled: memberId != null,
  });
  const query = memberId == null ? own : staff;
  const b = query.data;
  if (query.isLoading || query.error || !b) return null;
  const parts = (b.parts ?? []).flatMap((p) => (p.bodyPart ? [{ ...p, bodyPart: p.bodyPart, sessions: p.sessions ?? 0 }] : []));
  const sessions = b.sessions ?? 0;
  const focus = b.focus?.bodyPart ? { bodyPart: b.focus.bodyPart, reason: b.focus.reason } : null;
  const max = Math.max(1, ...parts.map((p) => p.sessions));
  const part = (p: BodyPart) => t(`workoutLog.part.${p}`);

  return (
    <section className="pp-balance" aria-labelledby="pp-balance-title">
      <div className="pp-balance__head">
        <h2 id="pp-balance-title">{t('workoutBalance.title')}</h2>
        <div className="pp-qlog__chips" role="group" aria-label={t('workoutBalance.window')}>
          {([7, 30] as const).map((d) => (
            <button key={d} type="button" className="pp-qlog__chip pp-qlog__chip--sm" aria-pressed={days === d} onClick={() => setDays(d)}>
              {t('workoutBalance.days', { count: d })}
            </button>
          ))}
        </div>
      </div>
      <p className="pp-balance__sum">{t('workoutBalance.summary', { count: sessions, minutes: b.minutes ?? 0 })}</p>
      <ul className="pp-balance__bars">
        {parts.map((p) => (
          <li key={p.bodyPart}>
            <span className="pp-balance__name">
              <span aria-hidden="true">{PART_ICON[p.bodyPart]}</span> {part(p.bodyPart)}
            </span>
            <span className="pp-balance__track" aria-hidden="true">
              <span style={{ width: `${Math.round((p.sessions / max) * 100)}%` }} />
            </span>
            <small>{p.daysSince == null ? t('workoutBalance.never') : p.daysSince === 0 ? t('workoutBalance.today') : t('workoutBalance.ago', { count: p.daysSince })}</small>
          </li>
        ))}
      </ul>
      {!b.minSessionsMet ? (
        <p className="pp-qlog__note">{t('workoutBalance.logMore', { count: Math.max(0, MIN_SESSIONS - sessions), min: MIN_SESSIONS })}</p>
      ) : (
        <>
          {!!b.missed?.length && (
            <div className="pp-balance__missed">
              <span>{t('workoutBalance.missing')}</span>
              {b.missed.map((p) => (
                <span key={p} className="pp-balance__chip">
                  {PART_ICON[p]} {part(p)}
                </span>
              ))}
            </div>
          )}
          {focus && (
            <p className="pp-balance__focus">
              <b>{t('workoutBalance.focusNext', { part: part(focus.bodyPart) })}</b>{' '}
              {t(b.suggestionKey && b.suggestionKey !== 'workoutBalance.logMore' ? b.suggestionKey : FOCUS_KEY[(focus.reason ?? 'LEAST_TRAINED') as keyof typeof FOCUS_KEY], { part: part(focus.bodyPart), days: b.days })}
            </p>
          )}
        </>
      )}
    </section>
  );
};

/** "Today try: Legs" on Today (D95), when there are enough sessions to suggest one. */
export const TodayTryChip = () => {
  const { t } = useTranslation();
  const b = useBalance(30).data;
  const focus = b?.minSessionsMet ? b.focus?.bodyPart : undefined;
  if (!focus) return null;
  return (
    <a href="#pp-qlog-card-title" className="pp-balance__try">
      <span aria-hidden="true">{PART_ICON[focus]}</span> {t('workoutBalance.todayTry', { part: t(`workoutLog.part.${focus}`) })}
    </a>
  );
};
