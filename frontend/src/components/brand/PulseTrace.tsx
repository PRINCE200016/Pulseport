import { useId } from 'react';
import './brand.css';

interface PulseTraceProps {
  /** Draws left to right on a 1.2 s loop (loading); static under reduced motion. */
  animated?: boolean;
  /** A level line with no rise: status pages that are waiting or paused. */
  flat?: boolean;
  width?: number;
  className?: string;
}

/**
 * The brand's motif (Design.md 1.3, D46): a momentum line that steps up twice and ends in a dot,
 * like a training log going up. Used for loading, empty and status states.
 */
export const PulseTrace = ({ animated = false, flat = false, width = 160, className }: PulseTraceProps) => (
  <svg
    className={['pp-trace', animated ? 'pp-trace--animated' : '', flat ? 'pp-trace--flat' : '', className].filter(Boolean).join(' ')}
    width={width}
    height={(width * 48) / 160}
    viewBox="0 0 160 48"
    fill="none"
    aria-hidden="true"
    focusable="false"
  >
    <path
      pathLength={1}
      d={flat ? 'M6 26 H146' : 'M6 40 H44 L60 27 H90 L106 12 H146'}
      stroke="currentColor"
      strokeWidth={4}
      strokeLinecap="round"
      strokeLinejoin="round"
    />
    <circle className="pp-trace__dot" cx={152} cy={flat ? 26 : 12} r={5} />
  </svg>
);

/** The open ring of the SYNO logo (D61): its arc, with a gap at the top right, on a 32 x 32 box. */
export const RING_PATH = 'M26.34 12.24A11 11 0 1 1 19.76 5.66';

/**
 * The mark alone: the thick open ring of SYNO (the O), green to teal with a gap at the top right
 * (D61). Used where space is small (rails, avatars, favicons); decorative, so hidden from readers.
 */
export const LogoMark = ({ size = 28 }: { size?: number }) => {
  const gradient = `pp-ring-g${useId().replace(/:/g, '')}`;
  return (
    <svg className="pp-logo__mark" width={size} height={size} viewBox="0 0 32 32" aria-hidden="true" focusable="false">
      <defs>
        <linearGradient id={gradient} x1="5" y1="27" x2="27" y2="5" gradientUnits="userSpaceOnUse">
          <stop offset="0" stopColor="#22C55E" />
          <stop offset="1" stopColor="#14B8A6" />
        </linearGradient>
      </defs>
      <path d={RING_PATH} fill="none" stroke={`url(#${gradient})`} strokeWidth="6.5" strokeLinecap="round" />
    </svg>
  );
};

/**
 * Logo: the SYNO wordmark, bold uppercase SYN followed by the ring as the O (D61). Read out as
 * "SYNO". Without the wordmark it is the ring alone.
 */
export const Logo = ({ wordmark = true, size = 28, inverse = false }: { wordmark?: boolean; size?: number; inverse?: boolean }) =>
  wordmark ? (
    <span className={inverse ? 'pp-logo pp-logo--inverse' : 'pp-logo'} role="img" aria-label="SYNO" style={{ fontSize: Math.round(size * 0.82) }}>
      <span className="pp-logo__word" aria-hidden="true">
        SYN
        <LogoMark size={Math.round(size * 0.74)} />
      </span>
    </span>
  ) : (
    <span className={inverse ? 'pp-logo pp-logo--inverse' : 'pp-logo'}>
      <LogoMark size={size} />
    </span>
  );
