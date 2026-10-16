import { useEffect, useRef, useState, type ReactNode } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { animate } from 'motion/react';
import { m, useReducedMotion, EASE_IN_OUT, EASE_OUT } from '../../../components/motion/motion';
import { formatMinutes, formatNumber } from '../../../utils/format';
import { readFlag, writeFlag } from '../storage';
import '../member.css';

const SIZE = 220;
const C = SIZE / 2;
/** Outer Steps, middle Sleep, inner Water (Design.md 7.2): stroke 14 / 12 / 10 px, 6 px apart. */
const RINGS = [
  { key: 'steps', r: 103, width: 14, color: 'var(--pp-pulse)' },
  { key: 'sleep', r: 84, width: 12, color: 'var(--pp-sleep)' },
  { key: 'water', r: 67, width: 10, color: 'var(--pp-water)' },
] as const;
export type RingKey = (typeof RINGS)[number]['key'];

const FILL_FLAG = 'pp-pulse-filled';

/** The first fill runs once per day per session (Design.md 5); later renders show the value at once. */
const useFirstFillOfDay = (date: string | undefined) => {
  const reduced = useReducedMotion();
  const [first] = useState(() => !reduced && !!date && readFlag('session', FILL_FLAG) !== date);
  useEffect(() => {
    if (date) writeFlag('session', FILL_FLAG, date);
  }, [date]);
  return first;
};

/** Counts the centre number up with the ring on the first fill. */
const CountUp = ({ value, run }: { value: number; run: boolean }) => {
  const ref = useRef<HTMLSpanElement>(null);
  useEffect(() => {
    if (!run || !ref.current) return;
    const node = ref.current;
    const controls = animate(0, value, {
      duration: 0.7,
      ease: EASE_IN_OUT,
      onUpdate: (v) => {
        node.textContent = formatNumber(Math.round(v));
      },
    });
    return () => controls.stop();
  }, [value, run]);
  return <span ref={ref}>{formatNumber(run ? 0 : value)}</span>;
};

interface TodayPulseProps {
  date?: string;
  steps: number;
  sleepMinutes: number;
  water: number;
  goals: { stepGoal: number; sleepGoalMinutes: number; waterGoal: number };
}

/**
 * The signature element (Design.md 7.2): three concentric rings for today's steps, sleep and water.
 * A ring at or over its goal completes and shows a Turmeric tick at 12 o'clock. Tapping a ring
 * opens that field on Log; the chips below carry the same links for keyboard and screen readers.
 */
export const TodayPulse = ({ date, steps, sleepMinutes, water, goals }: TodayPulseProps) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const first = useFirstFillOfDay(date);
  const values: Record<RingKey, [number, number]> = {
    steps: [steps, goals.stepGoal],
    sleep: [sleepMinutes, goals.sleepGoalMinutes],
    water: [water, goals.waterGoal],
  };

  return (
    <div className="pp-pulse-ring">
      <svg width={SIZE} height={SIZE} viewBox={`0 0 ${SIZE} ${SIZE}`} aria-hidden="true" focusable="false">
        {RINGS.map((ring) => {
          const [value, goal] = values[ring.key];
          const progress = goal > 0 ? Math.min(value / goal, 1) : 0;
          const hit = goal > 0 && value >= goal;
          return (
            <g key={ring.key} className="pp-pulse-ring__ring" onClick={() => navigate(`/app/log#${ring.key}`)}>
              <circle cx={C} cy={C} r={ring.r} fill="none" stroke="var(--pp-border)" strokeWidth={ring.width} />
              <m.circle
                cx={C}
                cy={C}
                r={ring.r}
                fill="none"
                stroke={ring.color}
                strokeWidth={ring.width}
                strokeLinecap="round"
                pathLength={1}
                strokeDasharray="1 1"
                transform={`rotate(-90 ${C} ${C})`}
                initial={{ strokeDashoffset: first ? 1 : 1 - progress }}
                animate={{ strokeDashoffset: 1 - progress }}
                transition={{ duration: first ? 0.7 : 0.3, ease: EASE_IN_OUT }}
                // a zero-length round cap would still draw a dot
                style={{ opacity: progress > 0 ? 1 : 0 }}
              />
              {hit && (
                <>
                  {/* goal hit: the ring flashes Turmeric once (400 ms) */}
                  <m.circle
                    cx={C}
                    cy={C}
                    r={ring.r}
                    fill="none"
                    stroke="var(--pp-turmeric)"
                    strokeWidth={ring.width}
                    initial={{ opacity: 0 }}
                    animate={{ opacity: [0, 0.9, 0] }}
                    transition={{ duration: 0.4, ease: EASE_OUT, delay: first ? 0.7 : 0 }}
                  />
                  <m.g
                    initial={{ opacity: 0, scale: 0.6 }}
                    animate={{ opacity: 1, scale: 1 }}
                    transition={{ duration: 0.2, ease: EASE_OUT, delay: first ? 0.7 : 0 }}
                    style={{ transformOrigin: `${C}px ${C - ring.r}px`, transformBox: 'view-box' }}
                  >
                    <circle cx={C} cy={C - ring.r} r={ring.width / 2 + 2} fill="var(--pp-turmeric)" />
                    <path
                      d={`M${C - 3} ${C - ring.r} l2.2 2.2 l4 -4.4`}
                      fill="none"
                      stroke="#17162B"
                      strokeWidth={1.8}
                      strokeLinecap="round"
                      strokeLinejoin="round"
                    />
                  </m.g>
                </>
              )}
            </g>
          );
        })}
      </svg>
      <div className="pp-pulse-ring__centre" aria-hidden="true">
        <span className="pp-pulse-ring__value pp-stat">
          <CountUp value={steps} run={first} />
        </span>
        <span className="pp-pulse-ring__caption">{t('member.home.ofSteps', { goal: formatNumber(goals.stepGoal) })}</span>
      </div>
      <p className="pp-visually-hidden">
        {t('member.home.ringSummary', {
          steps: formatNumber(steps),
          stepGoal: formatNumber(goals.stepGoal),
          sleep: formatMinutes(sleepMinutes),
          sleepGoal: formatMinutes(goals.sleepGoalMinutes),
          water: formatNumber(water),
          waterGoal: formatNumber(goals.waterGoal),
        })}
      </p>
    </div>
  );
};

/** Icon + value + goal under the ring (Design.md 7.2). Under goal stays neutral, never red. */
export const MetricChip = ({ icon, children, to, hit }: { icon: ReactNode; children: ReactNode; to: string; hit?: boolean }) => (
  <Link to={to} className={`pp-metric-chip pp-pressable${hit ? ' pp-metric-chip--hit' : ''}`}>
    <span className="pp-metric-chip__icon" aria-hidden="true">
      {icon}
    </span>
    <span className="pp-metric-chip__text">{children}</span>
  </Link>
);

