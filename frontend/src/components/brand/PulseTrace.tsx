import './brand.css';

interface PulseTraceProps {
  /** Draws left to right on a 1.2 s loop (loading); static under reduced motion. */
  animated?: boolean;
  /** Flat line with no peak: status pages that are waiting or paused. */
  flat?: boolean;
  width?: number;
  className?: string;
}

/** The brand's only decorative motif (Design.md 1.3): flat line, one sharp peak, flat line. */
export const PulseTrace = ({ animated = false, flat = false, width = 160, className }: PulseTraceProps) => (
  <svg
    className={['pp-trace', animated ? 'pp-trace--animated' : '', className].filter(Boolean).join(' ')}
    width={width}
    height={(width * 48) / 160}
    viewBox="0 0 160 48"
    fill="none"
    aria-hidden="true"
    focusable="false"
  >
    <path
      pathLength={1}
      d={flat ? 'M2 30 H158' : 'M2 30 H62 L72 30 L80 6 L90 42 L98 30 H158'}
      stroke="currentColor"
      strokeWidth={3}
      strokeLinecap="round"
      strokeLinejoin="round"
    />
  </svg>
);

/** Logo: "port" outline with the pulse passing through, plus the wordmark (Design.md 2.1). */
export const Logo = ({ wordmark = true, size = 28 }: { wordmark?: boolean; size?: number }) => (
  <span className="pp-logo">
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" aria-hidden="true" focusable="false">
      <rect x="3" y="3" width="18" height="18" rx="5" stroke="var(--pp-logo-outline)" strokeWidth="2" />
      <path
        d="M1 13 H8 L10 13 L12 7 L14 17 L16 13 H23"
        stroke="var(--pp-pulse)"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
    {wordmark && <span className="pp-logo__word">PulsePort</span>}
  </span>
);
