import { useEffect, useId, useMemo, useRef, useState, type KeyboardEvent, type ReactNode } from 'react';
import { createPortal } from 'react-dom';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { CloseOutlined, SearchOutlined } from '@ant-design/icons';
import { AnimatePresence, m, useDragControls, type PanInfo } from 'motion/react';
import { useBodyScrollLock } from '../../hooks/useBodyScrollLock';
import { EASE_DRAWER, EASE_OUT } from '../motion/motion';
import './moreSheet.css';

export interface MoreSheetItem {
  to: string;
  label: string;
  /** One plain line under the label (D63); items with one are shown as rows. */
  description?: string;
  icon: ReactNode;
  group: string;
  active: boolean;
  badge?: number;
  badgeLabel?: string;
}

export interface MoreSheetGroup {
  key: string;
  label: string;
}

interface MoreSheetProps {
  open: boolean;
  onClose: () => void;
  title: string;
  items: MoreSheetItem[];
  /** Group order and headings; items of a group not listed here are not shown. */
  groups: MoreSheetGroup[];
  /** Extra content under the grid (the account row). */
  footer?: ReactNode;
}

/** The search box appears only when the grid is long enough to need it. */
export const SEARCH_THRESHOLD = 8;

const sheetTransition = { duration: 0.28, ease: EASE_DRAWER };
const closeTransition = { duration: 0.22, ease: EASE_OUT };

/**
 * The More destinations on phone and tablet (D46): a bottom sheet at most 80% of the dynamic
 * viewport, with a drag handle, grouped icon tiles in a 3-4 column grid and a search box for long
 * menus. Closes on drag down, scrim tap, the close button, Esc and when a destination is chosen.
 * The page behind is locked; focus stays inside and returns to the More button on close.
 */
export const MoreSheet = (props: MoreSheetProps) =>
  createPortal(<AnimatePresence>{props.open && <MorePanel key="more" {...props} />}</AnimatePresence>, document.body);

const MorePanel = ({ onClose, title, items, groups, footer }: MoreSheetProps) => {
  const { t } = useTranslation();
  const titleId = useId();
  const panelRef = useRef<HTMLDivElement>(null);
  const [query, setQuery] = useState('');
  const dragControls = useDragControls();
  useBodyScrollLock(true);

  // Focus the sheet on open and give focus back to the trigger on close
  useEffect(() => {
    const previous = document.activeElement as HTMLElement | null;
    panelRef.current?.focus({ preventScroll: true });
    return () => previous?.focus?.({ preventScroll: true });
  }, []);

  const needle = query.trim().toLocaleLowerCase();
  const visible = useMemo(
    () =>
      needle
        ? items.filter((item) => item.label.toLocaleLowerCase().includes(needle) || !!item.description?.toLocaleLowerCase().includes(needle))
        : items,
    [items, needle],
  );
  const sections = groups
    .map((group) => ({ ...group, items: visible.filter((item) => item.group === group.key) }))
    .filter((section) => section.items.length > 0);

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.key === 'Escape') {
      event.stopPropagation();
      onClose();
      return;
    }
    if (event.key !== 'Tab' || !panelRef.current) return;
    const focusable = Array.from(
      panelRef.current.querySelectorAll<HTMLElement>('a[href], button:not([disabled]), input:not([disabled])'),
    );
    if (!focusable.length) return;
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (event.shiftKey && (document.activeElement === first || document.activeElement === panelRef.current)) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  };

  const onDragEnd = (_: unknown, info: PanInfo) => {
    if (info.offset.y > 96 || info.velocity.y > 600) onClose();
  };

  return (
    <div className="pp-more" onKeyDown={onKeyDown}>
      <m.div
        className="pp-more__scrim"
        aria-hidden="true"
        data-testid="more-scrim"
        onClick={onClose}
        initial={{ opacity: 0 }}
        animate={{ opacity: 1 }}
        exit={{ opacity: 0, transition: closeTransition }}
        transition={{ duration: 0.25, ease: EASE_OUT }}
      />
      <m.div
        ref={panelRef}
        className="pp-more__panel"
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
        initial={{ y: '100%' }}
        animate={{ y: 0 }}
        exit={{ y: '100%', transition: closeTransition }}
        transition={sheetTransition}
        drag="y"
        dragListener={false}
        dragControls={dragControls}
        dragConstraints={{ top: 0, bottom: 0 }}
        dragElastic={{ top: 0, bottom: 0.7 }}
        onDragEnd={onDragEnd}
      >
        <div className="pp-more__head" onPointerDown={(event) => dragControls.start(event)}>
          <span className="pp-more__handle" aria-hidden="true" />
          <div className="pp-more__titlebar">
            <h2 className="pp-more__title" id={titleId}>
              {title}
            </h2>
            <button
              type="button"
              className="pp-more__close pp-pressable"
              aria-label={t('nav.close')}
              onPointerDown={(event) => event.stopPropagation()}
              onClick={onClose}
            >
              <CloseOutlined />
            </button>
          </div>
          {items.length > SEARCH_THRESHOLD && (
            <label className="pp-more__search" onPointerDown={(event) => event.stopPropagation()}>
              <SearchOutlined aria-hidden="true" />
              <input
                type="search"
                value={query}
                onChange={(event) => setQuery(event.target.value)}
                placeholder={t('nav.moreSearch')}
                aria-label={t('nav.moreSearch')}
                enterKeyHint="search"
                autoComplete="off"
              />
            </label>
          )}
        </div>

        <div className="pp-more__body">
          {sections.map((section) => (
            <section key={section.key} className="pp-more__group" aria-labelledby={`${titleId}-${section.key}`}>
              <h3 className="pp-more__group-title" id={`${titleId}-${section.key}`}>
                {section.label}
              </h3>
              <ul className={section.items.some((item) => item.description) ? 'pp-more__grid pp-more__grid--rows' : 'pp-more__grid'}>
                {section.items.map((item, index) => (
                  <li key={item.to} style={{ ['--i' as string]: index }}>
                    <Link
                      to={item.to}
                      className="pp-more__tile pp-pressable"
                      aria-current={item.active ? 'page' : undefined}
                      onClick={onClose}
                    >
                      <span className="pp-more__icon" aria-hidden="true">
                        {item.icon}
                        {!!item.badge && <span className="pp-badge">{item.badge > 99 ? '99+' : item.badge}</span>}
                      </span>
                      <span className="pp-more__text">
                        <span className="pp-more__label">{item.label}</span>
                        {item.description && <span className="pp-more__desc">{item.description}</span>}
                      </span>
                      {!!item.badge && item.badgeLabel && <span className="pp-visually-hidden">{item.badgeLabel}</span>}
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
          ))}
          {!sections.length && (
            <p className="pp-more__empty" role="status">
              {t('nav.moreNoMatch', { query: query.trim() })}
            </p>
          )}
          {footer && <div className="pp-more__footer">{footer}</div>}
        </div>
      </m.div>
    </div>
  );
};
