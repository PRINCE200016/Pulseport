import { FireOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { formatNumber } from '../../../utils/format';

const STEP = 20;
const BASE = 28;

/**
 * Last 14 days as a pulse line: a Turmeric peak for each logged day, flat neutral for a missed one
 * (never red), with the current streak and a flame on the right (Design.md 7.2). Without `days`
 * only the number and the flame show.
 */
export const StreakTrace = ({ streak, days }: { streak: number; days?: boolean[] }) => {
  const { t } = useTranslation();
  const width = (days?.length ?? 0) * STEP;
  const logged = days?.filter(Boolean).length ?? 0;
  const label = streak > 0 ? t('member.streak.days', { count: streak, value: formatNumber(streak) }) : t('member.streak.none');

  return (
    <section className="pp-streak" aria-label={t('member.streak.title')}>
      {days && days.length > 0 && (
        <svg
          className="pp-streak__trace"
          viewBox={`0 0 ${width} 40`}
          preserveAspectRatio="none"
          role="img"
          aria-label={t('member.streak.trace', { count: days.length, logged })}
        >
          <path d={`M0 ${BASE} H${width}`} className="pp-streak__flat" />
          {days.map((on, i) =>
            on ? (
              <path
                key={i}
                className="pp-streak__peak"
                d={`M${i * STEP + 3} ${BASE} L${i * STEP + 8} 6 L${i * STEP + 13} 36 L${i * STEP + 17} ${BASE}`}
              />
            ) : null,
          )}
        </svg>
      )}
      <p className={`pp-streak__count${streak > 0 ? '' : ' pp-streak__count--none'}`}>
        <FireOutlined aria-hidden="true" className="pp-streak__flame" />
        <span>{label}</span>
      </p>
    </section>
  );
};
