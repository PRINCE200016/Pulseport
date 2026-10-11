import { useState } from 'react';
import { DatePicker, Select } from 'antd';
import { useQuery } from '@tanstack/react-query';
import dayjs from 'dayjs';
import { useTranslation } from 'react-i18next';
import { PageHeader } from '../../components/ui/Page';
import { DataTable, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { FilterBar } from '../../components/ui/controls';
import { useDebouncedValue } from '../../hooks/useDebouncedValue';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDate, formatDateTime } from '../../utils/format';
import { api, keys, type AuditEntry } from './api';
import './platform.css';

/** Action codes that can appear in the audit log (Design.md 13.2.4). */
const ACTIONS = [
  'GYM_APPROVED', 'GYM_REJECTED', 'GYM_ON_HOLD', 'GYM_BLOCKED', 'GYM_ACTIVATED', 'GYM_RENEWED', 'GYM_GRACE_STARTED', 'GYM_AUTO_BLOCKED',
  'SUBSCRIPTION_RECORDED', 'SUBSCRIPTIONS_EXPIRED', 'GYMS_WITHOUT_SUBSCRIPTION', 'PLAN_CREATED', 'PLAN_UPDATED', 'PLAN_STATUS_CHANGED',
  'SETTINGS_UPDATED', 'GYM_PROFILE_UPDATED', 'BRANCH_CREATED', 'BRANCH_UPDATED', 'BRANCH_STATUS_CHANGED', 'BRANCH_SETTINGS_UPDATED',
  'BRANCH_ADMIN_CREATED', 'BRANCH_ADMIN_UPDATED', 'BRANCH_ADMIN_STATUS_CHANGED', 'BRANCH_ADMIN_PASSWORD_RESET',
  'WORKOUT_TYPE_CREATED', 'WORKOUT_TYPE_UPDATED',
];

/** Gym search-select backed by GET /platform/gyms?search=. */
const GymPicker = ({ value, onChange, label }: { value: string; onChange: (v: string) => void; label: string }) => {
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

const DateFilter = ({ value, onChange, label }: { value: string; onChange: (v: string) => void; label: string }) => (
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

const detailText = (v: unknown) => (v !== null && typeof v === 'object' ? JSON.stringify(v) : String(v));

/** `details` as a key/value list behind a native disclosure (keyboard and screen reader friendly). */
const Details = ({ entry }: { entry: AuditEntry }) => {
  const { t } = useTranslation();
  const pairs = Object.entries(entry.details ?? {});
  if (!pairs.length) return <span className="pp-muted">-</span>;
  return (
    <details className="pp-audit-details">
      <summary>{t('platform.audit.showDetails')}</summary>
      <dl className="pp-kv">
        {pairs.map(([k, v]) => (
          <div key={k}>
            <dt>{k}</dt>
            <dd>{detailText(v)}</dd>
          </div>
        ))}
      </dl>
    </details>
  );
};

const AuditLogPage = () => {
  const { t } = useTranslation();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['gymId', 'action', 'from', 'to'] as const);
  const badRange = !!values.from && !!values.to && values.from > values.to;
  const query = usePagedQuery<AuditEntry>({
    queryKey: [...keys.audit, values],
    fetchPage: (p) => (badRange ? Promise.resolve({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 }) : api.audit({ ...values, page: p })),
    page,
    accumulate: compact,
  });
  const gymName = useQuery({ queryKey: keys.gym(values.gymId), queryFn: () => api.gym(values.gymId), enabled: !!values.gymId });

  const actionName = (code?: string) => t(`platform.audit.actions.${code}`, { defaultValue: code ?? '-' });
  const actor = (e: AuditEntry) =>
    e.actorRole === 'SYSTEM' || !e.actorRole ? t('platform.audit.system') : `${e.actorName ?? '-'}, ${t(`roles.${e.actorRole}`, { defaultValue: e.actorRole })}`;
  const target = (e: AuditEntry) =>
    e.targetType ? `${t(`platform.audit.targets.${e.targetType}`, { defaultValue: e.targetType })}${e.targetId != null ? ` #${e.targetId}` : ''}` : '-';

  return (
    <div className="pp-page">
      <PageHeader title={t('platform.audit.title')} />
      <FilterBar
        values={values}
        onApply={set}
        filters={[
          {
            key: 'gymId',
            label: t('platform.audit.gym'),
            chip: () => gymName.data?.name ?? t('platform.audit.gym'),
            render: (v, onChange) => <GymPicker value={v} onChange={onChange} label={t('platform.audit.gym')} />,
          },
          {
            key: 'action',
            label: t('platform.audit.action'),
            chip: actionName,
            render: (v, onChange) => (
              <Select
                className="pp-filter-select"
                showSearch
                allowClear
                optionFilterProp="label"
                value={v || undefined}
                onChange={(next) => onChange(next ?? '')}
                placeholder={t('platform.audit.anyAction')}
                aria-label={t('platform.audit.action')}
                options={ACTIONS.map((a) => ({ value: a, label: actionName(a) }))}
              />
            ),
          },
          { key: 'from', label: t('platform.audit.from'), chip: (v) => t('platform.audit.fromChip', { date: formatDate(v) }), render: (v, onChange) => <DateFilter value={v} onChange={onChange} label={t('platform.audit.from')} /> },
          { key: 'to', label: t('platform.audit.to'), chip: (v) => t('platform.audit.toChip', { date: formatDate(v) }), render: (v, onChange) => <DateFilter value={v} onChange={onChange} label={t('platform.audit.to')} /> },
        ]}
      />
      {badRange && (
        <p className="pp-field__error" role="alert">
          {t('platform.audit.badRange')}
        </p>
      )}
      <DataTable<AuditEntry>
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        caption={t('platform.audit.title')}
        empty={{ title: t('platform.audit.empty') }}
        mobileRender={(e) => (
          <div className="pp-list-card pp-audit-card">
            <div className="pp-list-card__body">
              <span className="pp-list-card__top">
                <span className="pp-list-card__title">{actionName(e.action)}</span>
                <span className="pp-muted pp-tabular">{formatDateTime(e.createdAt)}</span>
              </span>
              <span className="pp-list-card__meta">{actor(e)}</span>
              <span className="pp-list-card__key">{[target(e), e.gymName].filter(Boolean).join(' · ')}</span>
              <Details entry={e} />
            </div>
          </div>
        )}
        columns={[
          { title: t('platform.audit.time'), dataIndex: 'createdAt', render: (v: string) => <span className="pp-tabular">{formatDateTime(v)}</span> },
          { title: t('platform.audit.action'), dataIndex: 'action', render: (v: string) => actionName(v) },
          { title: t('platform.audit.actor'), key: 'actor', render: (_, e) => actor(e) },
          { title: t('platform.audit.target'), key: 'target', render: (_, e) => target(e) },
          { title: t('platform.audit.gym'), dataIndex: 'gymName', render: (v?: string) => v ?? '-' },
          { title: t('platform.audit.details'), key: 'details', render: (_, e) => <Details entry={e} /> },
        ]}
      />
    </div>
  );
};

export default AuditLogPage;
