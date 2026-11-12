import { useId, useRef, useState, type KeyboardEvent, type PointerEvent, type ReactNode } from 'react';
import { ArrowRightOutlined } from '@ant-design/icons';

/** Activity rings, outermost first: [colour, 0..1+]. Decorative; the numbers are shown as text next to them. An empty ring draws no dot. */
export const Rings = ({ size, rings, children }: { size: number; rings: [string, number][]; children?: ReactNode }) => {
  const sw = size * 0.1;
  const c = size / 2;
  return (
    <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} className="pp-app-rings" aria-hidden="true">
      {rings.map(([color, pct], i) => {
        const r = c - sw / 2 - i * (sw + 3);
        const len = 2 * Math.PI * r;
        return (
          <g key={color}>
            <circle cx={c} cy={c} r={r} fill="none" stroke={color} strokeOpacity={0.22} strokeWidth={sw} />
            {pct > 0 && (
              <circle
              cx={c}
              cy={c}
              r={r}
              fill="none"
              stroke={color}
              strokeWidth={sw}
              strokeLinecap="round"
              strokeDasharray={`${(len * Math.min(Math.max(pct, 0), 1)).toFixed(1)} ${len.toFixed(1)}`}
              transform={`rotate(-90 ${c} ${c})`}
            />
            )}
          </g>
        );
      })}
      {children}
    </svg>
  );
};

/** Pulsy, the member's buddy, as a friendly drop with a pulse line. */
export const Pulsy = ({ size = 40, mood = 'happy' }: { size?: number; mood?: 'happy' | 'wow' }) => {
  const id = useId();
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" aria-hidden="true" className="pp-app-pulsy">
      <defs>
        <linearGradient id={id} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#5EEAD4" />
          <stop offset="1" stopColor="#0F766E" />
        </linearGradient>
      </defs>
      <path d="M32 4C32 4 10 26 10 40a22 22 0 0044 0C54 26 32 4 32 4z" fill={`url(#${id})`} />
      <ellipse cx="24" cy="38" rx="4" ry="4.6" fill="#fff" />
      <ellipse cx="40" cy="38" rx="4" ry="4.6" fill="#fff" />
      <circle cx="25" cy="39" r="2.2" fill="#0B2B3A" />
      <circle cx="41" cy="39" r="2.2" fill="#0B2B3A" />
      {mood === 'wow' ? (
        <ellipse cx="32" cy="50" rx="4" ry="3.5" fill="#0B2B3A" />
      ) : (
        <path d="M26 48c3 3 9 3 12 0" stroke="#0B2B3A" strokeWidth="2.6" fill="none" strokeLinecap="round" />
      )}
      <circle cx="18" cy="46" r="3" fill="#FDA4AF" opacity=".7" />
      <circle cx="46" cy="46" r="3" fill="#FDA4AF" opacity=".7" />
      <path d="M14 22h7l3-6 4 12 3-6h5" stroke="#fff" strokeWidth="2.4" fill="none" strokeLinecap="round" strokeLinejoin="round" opacity=".9" />
    </svg>
  );
};

/**
 * Slide to confirm (punch in). A drag past 80% confirms; a plain tap does not, so a pocket touch
 * never punches in. Keyboard and screen readers activate the knob button directly.
 */
export const SlideToConfirm = ({
  label,
  sub,
  badge,
  busy,
  onConfirm,
}: {
  label: string;
  sub?: string;
  badge?: string;
  busy?: boolean;
  onConfirm: () => void;
}) => {
  const track = useRef<HTMLDivElement>(null);
  const start = useRef<number | null>(null);
  const [x, setX] = useState(0);
  const max = () => (track.current ? track.current.clientWidth - 68 : 240);

  const down = (e: PointerEvent<HTMLButtonElement>) => {
    if (busy) return;
    start.current = e.clientX - x;
    e.currentTarget.setPointerCapture?.(e.pointerId);
  };
  const move = (e: PointerEvent<HTMLButtonElement>) => {
    if (start.current === null) return;
    setX(Math.min(max(), Math.max(0, e.clientX - start.current)));
  };
  const up = () => {
    if (start.current === null) return;
    start.current = null;
    if (x >= max() * 0.8) {
      setX(max());
      onConfirm();
      window.setTimeout(() => setX(0), 600);
    } else setX(0);
  };

  return (
    <div className="pp-app-slider" ref={track}>
      <div className="pp-app-slider__fill" style={{ width: x + 62 }} aria-hidden="true" />
      <button
        type="button"
        className="pp-app-slider__knob"
        style={{ transform: `translateX(${x}px)` }}
        aria-label={label}
        disabled={busy}
        onPointerDown={down}
        onPointerMove={move}
        onPointerUp={up}
        onPointerCancel={up}
        // detail 0: a keyboard or assistive-technology click, never a finger tap
        onClick={(e) => e.detail === 0 && onConfirm()}
      >
        <ArrowRightOutlined />
      </button>
      <span className="pp-app-slider__label" aria-hidden="true">
        {label}
        {sub && <small>{sub}</small>}
      </span>
      {badge && <span className="pp-app-slider__badge">{badge}</span>}
    </div>
  );
};

const STEP = 15;
const DAY = 1440;
const toAngle = (minutes: number) => (minutes / DAY) * 2 * Math.PI - Math.PI / 2;
export const clock = (minutes: number) => `${String(Math.floor(minutes / 60) % 24).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;
export const toMinutesOfDay = (hhmm: string) => {
  const [h, m] = hhmm.split(':').map(Number);
  return ((h ?? 0) * 60 + (m ?? 0)) % DAY;
};

/**
 * Sleep dial: drag the moon (bedtime) and the sun (wake-up) around a 24-hour clock in 15-minute
 * steps. Each handle is a slider for the keyboard (arrows move 15 minutes).
 */
export const SleepDial = ({
  slept,
  woke,
  onChange,
  labels,
}: {
  slept: number;
  woke: number;
  onChange: (slept: number, woke: number) => void;
  labels: { slept: string; woke: string; format: (m: number) => string };
}) => {
  const size = 156;
  const c = size / 2;
  const r = 58;
  const svg = useRef<SVGSVGElement>(null);
  const dragging = useRef<'slept' | 'woke' | null>(null);
  const point = (m: number) => [c + r * Math.cos(toAngle(m)), c + r * Math.sin(toAngle(m))] as const;
  const [x1, y1] = point(slept);
  const [x2, y2] = point(woke);
  const span = (woke - slept + DAY) % DAY;

  const fromPointer = (e: PointerEvent<SVGSVGElement>) => {
    const box = svg.current!.getBoundingClientRect();
    const angle = Math.atan2(e.clientY - box.top - box.height / 2, e.clientX - box.left - box.width / 2) + Math.PI / 2;
    const minutes = ((((angle / (2 * Math.PI)) * DAY) % DAY) + DAY) % DAY;
    return (Math.round(minutes / STEP) * STEP) % DAY;
  };
  const move = (e: PointerEvent<SVGSVGElement>) => {
    if (!dragging.current) return;
    const m = fromPointer(e);
    if (dragging.current === 'slept') onChange(m, woke);
    else onChange(slept, m);
  };
  const key = (which: 'slept' | 'woke') => (e: KeyboardEvent<SVGGElement>) => {
    const delta = e.key === 'ArrowRight' || e.key === 'ArrowUp' ? STEP : e.key === 'ArrowLeft' || e.key === 'ArrowDown' ? -STEP : 0;
    if (!delta) return;
    e.preventDefault();
    if (which === 'slept') onChange((slept + delta + DAY) % DAY, woke);
    else onChange(slept, (woke + delta + DAY) % DAY);
  };
  const handle = (which: 'slept' | 'woke', x: number, y: number, emoji: string, color: string, value: number) => (
    <g
      role="slider"
      tabIndex={0}
      aria-label={labels[which]}
      aria-valuemin={0}
      aria-valuemax={DAY - STEP}
      aria-valuenow={value}
      aria-valuetext={labels.format(value)}
      onPointerDown={(e) => {
        dragging.current = which;
        svg.current?.setPointerCapture?.(e.pointerId);
      }}
      onKeyDown={key(which)}
      className="pp-app-dial__handle"
    >
      <circle cx={x} cy={y} r={16} fill="#fff" stroke={color} strokeWidth={3} />
      <text x={x} y={y + 5} textAnchor="middle" fontSize="15">
        {emoji}
      </text>
    </g>
  );
  const large = span > DAY / 2 ? 1 : 0;

  return (
    <svg
      ref={svg}
      width={size}
      height={size}
      viewBox={`0 0 ${size} ${size}`}
      className="pp-app-dial"
      onPointerMove={move}
      onPointerUp={() => (dragging.current = null)}
      onPointerCancel={() => (dragging.current = null)}
    >
      <circle cx={c} cy={c} r={r} fill="none" stroke="var(--pp-muted-soft)" strokeWidth={20} />
      <path d={`M${x1} ${y1} A${r} ${r} 0 ${large} 1 ${x2} ${y2}`} fill="none" stroke="#8B5CF6" strokeWidth={20} strokeLinecap="round" opacity={0.85} />
      {[0, 6, 12, 18].map((h) => {
        const a = toAngle(h * 60);
        return (
          <text
            key={h}
            x={c + (r - 26) * Math.cos(a)}
            y={c + (r - 26) * Math.sin(a) + 4}
            textAnchor="middle"
            fontSize="10"
            fill="var(--pp-text-tertiary)"
            aria-hidden="true"
          >
            {h === 0 ? '12a' : h === 12 ? '12p' : h > 12 ? `${h - 12}p` : `${h}a`}
          </text>
        );
      })}
      {handle('slept', x1, y1, '🌙', '#8B5CF6', slept)}
      {handle('woke', x2, y2, '☀️', '#F59E0B', woke)}
    </svg>
  );
};

/** Five-stat radar (0–100 each) with the values as text, for the Stats screen. */
export const Radar = ({ stats }: { stats: { label: string; value: number; color: string }[] }) => {
  const c = 110;
  const R = 76;
  const n = stats.length;
  const pt = (i: number, v: number) => {
    const a = ((-90 + (i * 360) / n) * Math.PI) / 180;
    return [c + R * v * Math.cos(a), c + R * v * Math.sin(a)] as const;
  };
  const poly = (v: (i: number) => number) => stats.map((_, i) => pt(i, v(i)).join(',')).join(' ');
  return (
    <svg width="100%" viewBox="-44 -16 308 244" className="pp-app-radar" aria-hidden="true">
      {[0.33, 0.66, 1].map((g) => (
        <polygon key={g} points={poly(() => g)} fill="none" stroke="var(--pp-border)" strokeWidth={1.5} />
      ))}
      <polygon points={poly((i) => stats[i]!.value / 100)} fill="rgba(20,184,166,.25)" stroke="#14B8A6" strokeWidth={3} strokeLinejoin="round" />
      {stats.map((s, i) => {
        const [x, y] = pt(i, s.value / 100);
        const [lx, ly] = pt(i, 1.3);
        return (
          <g key={s.label}>
            <circle cx={x} cy={y} r={5} fill={s.color} stroke="#fff" strokeWidth={2} />
            <text x={lx} y={ly} textAnchor="middle" fontSize="11" fontWeight={700} fill="var(--pp-text-secondary)">
              {s.label}
            </text>
            <text x={lx} y={ly + 15} textAnchor="middle" fontSize="13" fontWeight={800} fill={s.color}>
              {s.value}
            </text>
          </g>
        );
      })}
    </svg>
  );
};
