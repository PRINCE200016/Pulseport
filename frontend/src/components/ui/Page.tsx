import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { Skeleton } from 'antd';
import { RightOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { usePageChrome } from '../../app/chrome';
import { PulseTrace } from '../brand/PulseTrace';
import { m, motionTokens } from '../motion/motion';
import './ui.css';

interface PageHeaderProps {
  title: string;
  subtitle?: ReactNode;
  /** At most two visible buttons; extra actions go in a More menu (Design.md 6.2). */
  actions?: ReactNode;
  /** Detail pages: the top bar shows a back arrow to this route. */
  back?: string;
}

/**
 * Page title and actions. Below lg the admin top bar carries the title (h1) and this renders the
 * subtitle and actions only; from lg this row shows the title (Design.md 6.2). Exactly one h1 is
 * visible at any width. Member pages always show it here.
 */
export const PageHeader = ({ title, subtitle, actions, back }: PageHeaderProps) => {
  usePageChrome(title, back);
  return (
    <div className="pp-page-header">
      <div className="pp-page-header__text">
        <h1 className="pp-page-header__title">{title}</h1>
        {subtitle && <p className="pp-page-header__subtitle">{subtitle}</p>}
      </div>
      {actions && <div className="pp-page-header__actions">{actions}</div>}
    </div>
  );
};

/** A titled group of content; groups are separated by spacing, not cards (Design.md 1.5). */
export const Section = ({ title, action, children, id }: { title?: string; action?: ReactNode; children: ReactNode; id?: string }) => (
  <section className="pp-section" aria-labelledby={title && id ? id : undefined}>
    {(title || action) && (
      <div className="pp-section__head">
        {title && (
          <h3 className="pp-section__title" id={id}>
            {title}
          </h3>
        )}
        {action}
      </div>
    )}
    {children}
  </section>
);

interface StatCardProps {
  label: string;
  value: ReactNode;
  unit?: string;
  /** The list this number counts; the whole card becomes a link. */
  to?: string;
  tone?: 'neutral' | 'attention';
  loading?: boolean;
}

/** KPI number with its label under it (Design.md 7.1). */
export const StatCard = ({ label, value, unit, to, tone = 'neutral', loading }: StatCardProps) => {
  const body = (
    <>
      {loading ? (
        <Skeleton.Input active size="small" style={{ width: 72, height: 36 }} />
      ) : (
        <span className="pp-stat-card__value pp-stat">
          {value}
          {unit && <span className="pp-stat-card__unit"> {unit}</span>}
        </span>
      )}
      <span className="pp-stat-card__label">{label}</span>
    </>
  );
  const className = `pp-stat-card${tone === 'attention' ? ' pp-stat-card--attention' : ''}`;
  return to ? (
    <Link to={to} className={`${className} pp-pressable`}>
      {body}
    </Link>
  ) : (
    <div className={className}>{body}</div>
  );
};

export const StatGrid = ({ children }: { children: ReactNode }) => <div className="pp-stat-grid">{children}</div>;

export interface ActionStripItem {
  label: string;
  count: number | undefined;
  to: string;
}

/**
 * The admin dashboard's "needs action" row, the one bold element on admin screens (Design.md 1.4,
 * 7.1). Horizontal scroll on phone; zero counts render muted.
 */
export const ActionStrip = ({ items, label }: { items: ActionStripItem[]; label: string }) => (
  <nav className="pp-action-strip" aria-label={label}>
    {items.map((item) => (
      <Link
        key={item.to}
        to={item.to}
        className={`pp-action-strip__item pp-pressable${item.count ? '' : ' pp-action-strip__item--zero'}`}
      >
        <span className="pp-action-strip__count pp-stat">{item.count ?? '-'}</span>
        <span className="pp-action-strip__label">{item.label}</span>
      </Link>
    ))}
  </nav>
);

interface ListCardProps {
  title: ReactNode;
  status?: ReactNode;
  meta?: ReactNode;
  keyValue?: ReactNode;
  to?: string;
  /** A ⋯ button that opens the row's action sheet. */
  actions?: ReactNode;
}

/** Phone rendering of a table row: one card per record, max 4 lines, whole card tappable (7.1). */
export const ListCard = ({ title, status, meta, keyValue, to, actions }: ListCardProps) => {
  const content = (
    <>
      <span className="pp-list-card__top">
        <span className="pp-list-card__title">{title}</span>
        {status}
      </span>
      {meta && <span className="pp-list-card__meta">{meta}</span>}
      {keyValue && <span className="pp-list-card__key">{keyValue}</span>}
    </>
  );
  return (
    <div className="pp-list-card">
      {to ? (
        <Link to={to} className="pp-list-card__body pp-pressable">
          {content}
          <RightOutlined className="pp-list-card__chevron" aria-hidden="true" />
        </Link>
      ) : (
        <div className="pp-list-card__body">{content}</div>
      )}
      {actions && <div className="pp-list-card__actions">{actions}</div>}
    </div>
  );
};

interface EmptyStateProps {
  title: string;
  description?: string;
  action?: ReactNode;
}

/** Pulse trace + message + the action that fills the screen (Design.md 7.1, 4.1). */
export const EmptyState = ({ title, description, action }: EmptyStateProps) => (
  <m.div className="pp-empty" role="status" initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={motionTokens.base}>
    <span className="pp-empty__art" aria-hidden="true">
      <PulseTrace width={64} />
    </span>
    <p className="pp-empty__title">{title}</p>
    {description && <p className="pp-empty__description">{description}</p>}
    {action}
  </m.div>
);

/** Skeleton shaped like the final layout; never a lone spinner for page loads (7.1). */
export const PageSkeleton = ({ variant }: { variant: 'list' | 'dashboard' | 'form' | 'detail' | 'memberHome' }) => {
  const { t } = useTranslation();
  return (
    <div className="pp-skeleton" aria-busy="true">
      <span className="pp-visually-hidden" role="status">
        {t('common.loading')}
      </span>
      {variant === 'dashboard' && (
        <>
          <Skeleton.Button active block style={{ height: 72 }} />
          <div className="pp-stat-grid">
            {[0, 1, 2, 3].map((i) => (
              <Skeleton.Button key={i} active block style={{ height: 88 }} />
            ))}
          </div>
          <Skeleton active paragraph={{ rows: 4 }} />
        </>
      )}
      {variant === 'list' &&
        [0, 1, 2, 3, 4].map((i) => <Skeleton.Button key={i} active block style={{ height: 76, borderRadius: 10 }} />)}
      {variant === 'form' && <Skeleton active paragraph={{ rows: 7 }} />}
      {variant === 'detail' && (
        <>
          <Skeleton active avatar paragraph={{ rows: 2 }} />
          <Skeleton active paragraph={{ rows: 5 }} />
        </>
      )}
      {variant === 'memberHome' && (
        <>
          <Skeleton.Avatar active size={220} shape="circle" style={{ display: 'block', margin: '0 auto' }} />
          <Skeleton.Button active block style={{ height: 56 }} />
        </>
      )}
    </div>
  );
};
