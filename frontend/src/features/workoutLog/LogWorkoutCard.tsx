import { useState } from 'react';
import { Link } from 'react-router-dom';
import { Button } from 'antd';
import { CheckCircleFilled, PlusOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { formatDay, isoToday } from '../../utils/format';
import { addDays } from '../memberApp/game';
import { useSuggest } from './api';
import { QuickLogSheet } from './QuickLogSheet';
import './i18n';
import './workoutLog.css';

/**
 * "Log today's workout" on Today / Home (D94). When today is logged but a visit in the last two
 * days has no session yet, it offers that day instead ("Log yesterday's workout").
 */
export const LogWorkoutCard = ({ xp, guide }: { xp?: number; guide?: boolean }) => {
  const { t } = useTranslation();
  const today = isoToday();
  const days = [today, addDays(today, -1), addDays(today, -2)];
  const s0 = useSuggest(days[0]!);
  const s1 = useSuggest(days[1]!);
  const s2 = useSuggest(days[2]!);
  const [open, setOpen] = useState<string | null>(null);
  if (!s0.data) return null;
  const pending = [s0, s1, s2]
    .map((q, i) => ({ date: days[i]!, data: q.data }))
    .find(({ date, data }) => data && data.alreadyLogged == null && (date === today || data.durationMinutes != null));
  const loggedToday = s0.data.alreadyLogged != null;
  const date = pending?.date;
  const label = !date ? null : date === today ? t('workoutLog.cardToday') : date === days[1] ? t('workoutLog.cardYesterday') : t('workoutLog.cardDay', { date: formatDay(date) });

  return (
    <section className="pp-qlog-card" aria-labelledby="pp-qlog-card-title">
      <div className="pp-qlog-card__text">
        <h2 id="pp-qlog-card-title">{label ?? t('workoutLog.cardDone')}</h2>
        <p>
          {date
            ? pending?.data?.durationMinutes != null
              ? t('workoutLog.cardVisit', { count: pending.data.durationMinutes })
              : t('workoutLog.cardHint')
            : t('workoutLog.cardDoneHint')}
        </p>
        {guide && (
          <Link to="/app/workout" className="pp-qlog-card__guide">
            {t('workoutLog.guide')}
          </Link>
        )}
      </div>
      {date ? (
        <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => setOpen(date)}>
          {t('workoutLog.log')}
        </Button>
      ) : (
        loggedToday && (
          <Button size="large" icon={<CheckCircleFilled />} onClick={() => setOpen(today)}>
            {t('workoutLog.addAnother')}
          </Button>
        )
      )}
      <QuickLogSheet open={open !== null} date={open ?? today} xp={xp} onClose={() => setOpen(null)} />
    </section>
  );
};
