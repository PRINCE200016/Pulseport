import { useQuery } from '@tanstack/react-query';
import { FireOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { http } from '../../../api/http';
import { formatNumber } from '../../../utils/format';
import { meKeys, type ProgressDto } from '../api';
import '../member.css';

const DAYS = 14;
const SLOT = 20;
const H = 32;
const BASE = 22;

/** One day of the trace: an ECG peak when logged, flat when missed. */
const dayPath = (i: number, logged: boolean) => {
  const x = i * SLOT;
  return logged
    ? `M${x} ${BASE} L${x + 6} ${BASE} L${x + 9} ${BASE - 18} L${x + 12} ${BASE + 6} L${x + 14} ${BASE} L${x + SLOT} ${BASE}`
    : `M${x} ${BASE} L${x + SLOT} ${BASE}`;
};

/**
 * Last 14 days as a pulse line with the current streak (Design.md 7.2 StreakTrace). Peaks are
 * Turmeric; missed days stay flat and neutral, never red. The days come from /me/progress (month),
 * since /me/home carries only the streak number.
 */
export const StreakTrace = ({ streak }: { streak: number }) => {
  const { t } = useTranslation();
  const progress = useQuery({ queryKey: meKeys.progress('month'), queryFn: () => http.get<ProgressDto>('/me/progress', { range: 'month' }) });
  const days = (progress.data?.days ?? []).slice(-DAYS);
  const logged = days.filter((d) => d.logged).length;

  return (
    <section className="pp-streak" aria-label={t('member.streak.label')}>
      {days.length > 0 && (
        <svg
          className="pp-streak__trace"
          viewBox={`0 0 ${days.length * SLOT} ${H}`}
          preserveAspectRatio="none"
          role="img"
          aria-label={t('member.streak.summary', { logged, count: days.length })}
        >
          {days.map((d, i) => (
            <path
              key={d.date ?? i}
              d={dayPath(i, !!d.logged)}
              fill="none"
              stroke={d.logged ? 'var(--pp-turmeric)' : 'var(--pp-border-strong)'}
              strokeWidth={2}
              strokeLinecap="round"
              strokeLinejoin="round"
              vectorEffect="non-scaling-stroke"
            />
          ))}
        </svg>
      )}
      <p className="pp-streak__count">
        <FireOutlined className="pp-streak__flame" aria-hidden="true" />
        {streak > 0 ? t('member.streak.days', { count: streak, value: formatNumber(streak) }) : t('member.streak.none')}
      </p>
    </section>
  );
};
