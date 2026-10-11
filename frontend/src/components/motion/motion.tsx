import { Children, type ReactNode } from 'react';
import { LazyMotion, m, MotionConfig, type Transition } from 'motion/react';

// Design.md section 5 tokens as Motion transitions. UI motion stays at or below 300 ms and moves
// only transform and opacity.
export const EASE_OUT = [0.23, 1, 0.32, 1] as const;
export const EASE_IN_OUT = [0.77, 0, 0.175, 1] as const;
export const EASE_DRAWER = [0.32, 0.72, 0, 1] as const;

export const motionTokens = {
  press: { duration: 0.12, ease: EASE_OUT },
  fast: { duration: 0.16, ease: EASE_OUT },
  base: { duration: 0.2, ease: EASE_OUT },
  move: { duration: 0.2, ease: EASE_IN_OUT },
  sheet: { duration: 0.28, ease: EASE_DRAWER },
} satisfies Record<string, Transition>;

// Loaded after first paint: keeps the animation engine (with shared layout) out of the main bundle
const loadFeatures = () => import('./features').then((mod) => mod.default);

/**
 * Loads the DOM features including shared layout (the moving nav indicator) and follows the OS
 * reduced-motion setting:
 * transforms are dropped, opacity fades stay (Design.md 5 rule 10).
 */
export const MotionProvider = ({ children }: { children: ReactNode }) => (
  <LazyMotion features={loadFeatures} strict>
    <MotionConfig reducedMotion="user" transition={motionTokens.base}>
      {children}
    </MotionConfig>
  </LazyMotion>
);

/** One element entering: a short fade with a small rise. */
export const FadeIn = ({ children, delay = 0, className }: { children: ReactNode; delay?: number; className?: string }) => (
  <m.div
    className={className}
    initial={{ opacity: 0, y: 8 }}
    animate={{ opacity: 1, y: 0 }}
    transition={{ ...motionTokens.base, delay }}
  >
    {children}
  </m.div>
);

/**
 * A list arriving at once, on first load only: 40 ms between items, at most 6 staggered, never
 * blocking interaction (Design.md 5 rule 9). Items after the sixth appear with the sixth.
 */
export const Stagger = ({ children, className, as = 'div' }: { children: ReactNode; className?: string; as?: 'div' | 'ul' }) => {
  const Item = as === 'ul' ? m.li : m.div;
  const Wrapper = as === 'ul' ? 'ul' : 'div';
  return (
    <Wrapper className={className}>
      {Children.toArray(children).map((child, index) => (
        <Item
          key={(child as { key?: string }).key ?? index}
          initial={{ opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ ...motionTokens.base, delay: Math.min(index, 5) * 0.04 }}
        >
          {child}
        </Item>
      ))}
    </Wrapper>
  );
};

export { m, AnimatePresence, useReducedMotion } from 'motion/react';
