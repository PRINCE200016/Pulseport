import { useEffect, useState, type ReactNode } from 'react';
import { Link, useBlocker } from 'react-router-dom';
import { App, Button, DatePicker, Select, Switch } from 'antd';
import { MoreOutlined } from '@ant-design/icons';
import { Controller, type Control, type FieldPath, type FieldValues } from 'react-hook-form';
import { useQuery } from '@tanstack/react-query';
import dayjs from 'dayjs';
import { useTranslation } from 'react-i18next';
import { Sheet } from '../../components/Sheet';
import { FieldShell } from '../../components/form/form';
import { useDebouncedValue } from '../../hooks/useDebouncedValue';
import { formatCurrency, formatDateTime, formatNumber, NBSP } from '../../utils/format';
import { api, keys, type GymDetail, type GymStatus, type Plan } from './api';
import './platform.css';

/** Key/value list for detail sections. Empty values render "-". */
export const Kv = ({ items }: { items: [string, ReactNode][] }) => (
  <dl className="pp-kv">
    {items.map(([label, value]) => (
      <div key={label}>
        <dt>{label}</dt>
        <dd>{value ?? '-'}</dd>
      </div>
    ))}
  </dl>
);

export const TelLink = ({ phone }: { phone?: string | null }) => (phone ? <a href={`tel:${phone}`}>{phone}</a> : <>-</>);

/** Days-left tag: <= 1 day danger, <= 3 warning, <= 7 neutral; negative = in grace (Design.md 7.3 RenewalRow). */
export const DaysLeft = ({ days }: { days: number }) => {
  const { t } = useTranslation();
  const tone = days < 0 || days <= 1 ? 'danger' : days <= 3 ? 'warning' : days <= 7 ? 'neutral' : 'plain';
  const text = days < 0 ? t('platform.renewals.inGrace', { count: -days }) : t('platform.renewals.daysLeft', { count: days });
  return <span className={`pp-days pp-days--${tone}`}>{text}</span>;
};

/** Phone row actions: a 44 px ⋯ button that opens an action sheet (Design.md 6.2 Row actions). */
export const RowActions = ({ title, children }: { title: string; children: ReactNode }) => {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button
        type="text"
        className="pp-row-actions"
        icon={<MoreOutlined />}
        aria-label={t('platform.common.actionsFor', { name: title })}
        aria-haspopup="dialog"
        onClick={() => setOpen(true)}
      />
      <Sheet open={open} onClose={() => setOpen(false)} title={title}>
        <div className="pp-action-list" onClick={() => setOpen(false)}>
          {children}
        </div>
      </Sheet>
    </>
  );
};

/** "2 of 3 branches used"; at the limit the bar turns warning (Design.md 7.3 PlanLimitMeter). */
export const PlanLimitMeter = ({ label, used, max }: { label: string; used: number; max: number | null | undefined }) => {
  const { t } = useTranslation();
  const atLimit = max != null && used >= max;
  return (
    <div className="pp-meter">
      <div className="pp-meter__text">
        <span>{label}</span>
        <span className="pp-tabular">
          {max == null ? t('platform.gym.usageUnlimited', { used: formatNumber(used) }) : t('platform.gym.usageOf', { used: formatNumber(used), max: formatNumber(max) })}
        </span>
      </div>
      {max != null && (
        <div
          className={`pp-meter__track${atLimit ? ' pp-meter__track--limit' : ''}`}
          role="progressbar"
          aria-label={label}
          aria-valuemin={0}
          aria-valuemax={max}
          aria-valuenow={used}
        >
          <span className="pp-meter__fill" style={{ width: `${Math.min(100, max ? (used / max) * 100 : 100)}%` }} />
        </div>
      )}
      {atLimit && <span className="pp-field__hint">{t('platform.gym.atLimit')}</span>}
    </div>
  );
};

/**
 * Status path Pending → Active → Grace → Blocked with the current state highlighted and the known
 * timestamps (Design.md 7.3). States off the main path (on hold, rejected, deletion) are inserted
 * where they happen. Vertical on phone, horizontal from lg (CSS).
 */
export const GymLifecycleTimeline = ({ gym }: { gym: GymDetail }) => {
  const { t } = useTranslation();
  const status = gym.status ?? 'PENDING';
  let path: GymStatus[] = ['PENDING', 'ACTIVE', 'GRACE', 'BLOCKED'];
  if (status === 'REJECTED') path = ['PENDING', 'REJECTED'];
  if (status === 'ON_HOLD') path = ['PENDING', 'ACTIVE', 'GRACE', 'ON_HOLD', 'BLOCKED'];
  if (status === 'DELETION_SCHEDULED' || status === 'DELETED') path = [...path, status];
  const current = path.indexOf(status);
  const stamps: Partial<Record<GymStatus, string | undefined>> = {
    PENDING: gym.createdAt,
    ACTIVE: gym.approvedAt,
    BLOCKED: gym.blockedAt,
    DELETION_SCHEDULED: gym.deletionScheduledAt,
  };
  return (
    <ol className="pp-timeline" aria-label={t('platform.gym.timeline')}>
      {path.map((step, index) => {
        const state = index < current ? 'done' : index === current ? 'current' : 'upcoming';
        const stamp = stamps[step];
        return (
          <li key={step} className={`pp-timeline__step pp-timeline__step--${state}`} aria-current={state === 'current' ? 'step' : undefined}>
            <span className="pp-timeline__marker" aria-hidden="true" />
            <span className="pp-timeline__label">{t(`statusNames.${step}`)}</span>
            {stamp && state !== 'upcoming' && <span className="pp-timeline__time">{formatDateTime(stamp)}</span>}
          </li>
        );
      })}
    </ol>
  );
};

/** Plan picker option: "Starter Monthly · ₹999 · 1 branch, 200 members". */
export const usePlanText = () => {
  const { t } = useTranslation();
  const limits = (plan: Plan) =>
    `${t('platform.plans.branches', { count: plan.maxBranches ?? 0 })}, ${
      plan.maxMembers == null ? t('platform.plans.unlimitedMembers') : t('platform.plans.members', { count: plan.maxMembers, formatted: formatNumber(plan.maxMembers) })
    }`;
  const option = (plan: Plan) => ({
    value: plan.id!,
    label: `${plan.name} · ${formatCurrency(plan.price)}${NBSP}${t(`platform.plans.per.${plan.billingCycle}`)} · ${limits(plan)}`,
  });
  return { limits, option };
};

export const SwitchField = <T extends FieldValues>({
  control,
  name,
  label,
  hint,
}: {
  control: Control<T>;
  name: FieldPath<T>;
  label: string;
  hint?: string;
}) => (
  <Controller
    control={control}
    name={name}
    render={({ field, fieldState }) => (
      <FieldShell label={label} hint={hint} error={fieldState.error?.message}>
        {({ inputId, describedBy }) => (
          <Switch id={inputId} checked={!!field.value} onChange={field.onChange} ref={field.ref} aria-describedby={describedBy} className="pp-switch" />
        )}
      </FieldShell>
    )}
  />
);

/** Leaving a page with unsaved changes asks first (Design.md 1.5). */
export const useUnsavedGuard = (dirty: boolean) => {
  const { t } = useTranslation();
  const { modal } = App.useApp();
  const blocker = useBlocker(({ currentLocation, nextLocation }) => dirty && currentLocation.pathname !== nextLocation.pathname);
  useEffect(() => {
    if (blocker.state !== 'blocked') return;
    modal.confirm({
      title: t('unsaved.title'),
      content: t('unsaved.body'),
      okText: t('unsaved.leave'),
      cancelText: t('unsaved.stay'),
      okButtonProps: { danger: true },
      onOk: () => blocker.proceed(),
      onCancel: () => blocker.reset(),
    });
  }, [blocker, modal, t]);
};

/** Inline "doesn't exist" result with a way back (Design.md 9 NOT_FOUND). */
export const NotFoundBlock = ({ message, to, label }: { message: string; to: string; label: string }) => (
  <div className="pp-query-error" role="alert">
    <p className="pp-query-error__title">{message}</p>
    <Link to={to}>{label}</Link>
  </div>
);

/** Gym search-select backed by GET /platform/gyms?search=. */
export const GymPicker = ({ value, onChange, label }: { value: string; onChange: (v: string) => void; label: string }) => {
  const { t } = useTranslation();
  const [search, setSearch] = useState('');
  const debounced = useDebouncedValue(search);
  const gyms = useQuery({ queryKey: [...keys.gyms, 'picker', debounced], queryFn: () => api.gyms({ search: debounced, size: 20, sort: 'name,asc' }) });
  const selected = useQuery({ queryKey: keys.gym(value), queryFn: () => api.gym(value), enabled: !!value });
  const options = (gyms.data?.items ?? []).map((g) => ({ value: String(g.id), label: g.name ?? '' }));
  if (value && selected.data && !options.some((o) => o.value === value)) options.unshift({ value, label: selected.data.name ?? value });
  return (
    <Select
      className="pp-filter-select"
      showSearch
      allowClear
      filterOption={false}
      value={value || undefined}
      onSearch={setSearch}
      onChange={(v) => onChange(v ?? '')}
      options={options}
      loading={gyms.isFetching}
      placeholder={t('platform.audit.anyGym')}
      aria-label={label}
      notFoundContent={t('platform.audit.noGyms')}
    />
  );
};

export const DateFilter = ({ value, onChange, label }: { value: string; onChange: (v: string) => void; label: string }) => (
  <DatePicker
    className="pp-filter-select"
    value={value ? dayjs(value) : null}
    onChange={(d) => onChange(d ? d.format('YYYY-MM-DD') : '')}
    format="DD MMM YYYY"
    inputReadOnly
    aria-label={label}
    placeholder={label}
  />
);
