import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { LayoutGroup, m } from 'motion/react';
import { motionTokens } from '../motion/motion';

export interface BottomNavEntry {
  to: string;
  label: string;
  icon: ReactNode;
  active: boolean;
  /** Count badge (approvals, renewals); hidden at 0. */
  badge?: number;
  /** Text alternative for the badge, e.g. "4 pending approvals". */
  badgeLabel?: string;
  className?: string;
}

interface NavItemsProps {
  items: BottomNavEntry[];
  more?: { label: string; icon: ReactNode; onOpen: () => void; expanded: boolean };
}

const Items = ({ items, more }: NavItemsProps) => (
  <>
    {items.map((item) => (
      <Link
        key={item.to}
        to={item.to}
        className={['pp-bottomnav__item', 'pp-pressable', item.className].filter(Boolean).join(' ')}
        aria-current={item.active ? 'page' : undefined}
      >
        <span className="pp-bottomnav__icon" aria-hidden="true">
          {item.active && <m.span layoutId="pp-nav-pill" className="pp-bottomnav__pill" transition={motionTokens.move} />}
          {item.icon}
          {!!item.badge && <span className="pp-badge">{item.badge > 99 ? '99+' : item.badge}</span>}
        </span>
        <span className="pp-bottomnav__label">{item.label}</span>
        {!!item.badge && item.badgeLabel && <span className="pp-visually-hidden">{item.badgeLabel}</span>}
      </Link>
    ))}
    {more && (
      <button
        type="button"
        className="pp-bottomnav__item pp-pressable"
        onClick={more.onOpen}
        aria-haspopup="dialog"
        aria-expanded={more.expanded}
      >
        <span className="pp-bottomnav__icon" aria-hidden="true">
          {more.icon}
        </span>
        <span className="pp-bottomnav__label">{more.label}</span>
      </button>
    )}
  </>
);

/** Phone navigation for every shell (Design.md 7.1): a nav landmark, labels always visible. */
export const BottomNav = (props: NavItemsProps) => {
  const { t } = useTranslation();
  return (
    <>
      <nav className="pp-bottomnav" aria-label={t('nav.main')}>
        <LayoutGroup id="bottomnav">
          <Items {...props} />
        </LayoutGroup>
      </nav>
      {/* Blurs and blocks the strip under the floating bar */}
      <div className="pp-nav-shield" aria-hidden="true" />
    </>
  );
};

/** Tablet navigation: same items as the bottom nav in a 72 px rail. */
export const NavRail = (props: NavItemsProps & { header?: ReactNode }) => {
  const { t } = useTranslation();
  return (
    <nav className="pp-rail" aria-label={t('nav.main')}>
      {props.header}
      <LayoutGroup id="rail">
        <Items {...props} />
      </LayoutGroup>
    </nav>
  );
};
