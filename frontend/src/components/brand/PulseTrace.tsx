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

/** The mark alone: an indigo tile with a bold P and an ember chevron for progress (Design.md 2.1). */
export const LogoMark = ({ size = 28 }: { size?: number }) => {
  const gradient = `pp-logo-g${useId().replace(/:/g, '')}`;
  return (
    <svg className="pp-logo__mark" width={size} height={size} viewBox="0 0 32 32" aria-hidden="true" focusable="false">
      <defs>
        <linearGradient id={gradient} x1="0" y1="0" x2="32" y2="32" gradientUnits="userSpaceOnUse">
          <stop offset="0" stopColor="#4F46E5" />
          <stop offset="1" stopColor="#6D28D9" />
        </linearGradient>
      </defs>
      <rect width="32" height="32" rx="9" fill={`url(#${gradient})`} />
      <path d="M11 24.5V7.5h6.25a5.25 5.25 0 0 1 0 10.5H11" fill="none" stroke="#FFFFFF" strokeWidth="3.2" strokeLinecap="round" strokeLinejoin="round" />
      <path d="M18.5 25.5l3.5-3.5 3.5 3.5" fill="none" stroke="#FF8A4C" strokeWidth="2.8" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
};

/** Logo: the mark plus the "PulsePort" wordmark (Design.md 2.1). */
export const Logo = ({ wordmark = true, size = 28, inverse = false }: { wordmark?: boolean; size?: number; inverse?: boolean }) => (
  <span className={inverse ? 'pp-logo pp-logo--inverse' : 'pp-logo'}>
    <LogoMark size={size} />
    {wordmark && (
      <span className="pp-logo__word">
        Pulse<span className="pp-logo__port">Port</span>
      </span>
    )}
  </span>
);
