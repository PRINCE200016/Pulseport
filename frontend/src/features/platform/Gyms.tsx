import { useEffect, useState } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { PlusOutlined } from '@ant-design/icons';
import { Button, Input, Segmented, Select } from 'antd';
import { useTranslation } from 'react-i18next';
import { StatusTag } from '../../components/StatusTag';
import { ListCard, PageHeader } from '../../components/ui/Page';
import { DataTable, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { FilterBar, StickyActionBar } from '../../components/ui/controls';
import { toApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDate } from '../../utils/format';
import { api, keys, type GymListItem } from './api';
import './platform.css';

const STATUSES = ['ACTIVE', 'GRACE', 'ON_HOLD', 'BLOCKED', 'PENDING', 'REJECTED'];
const SORTS = ['createdAt,desc', 'createdAt,asc', 'name,asc', 'gymCode,asc'];
// Branch and member counts on the list (D96) are newer than the generated API types
type GymRow = GymListItem & { branchCount?: number; activeMembers?: number; totalMembers?: number; subscriptionStatus?: string };

/** Commits on blur or Enter so typing a city does not fire a request per key. */
const CityInput = ({ value, onChange, label }: { value: string; onChange: (v: string) => void; label: string }) => {
  const [text, setText] = useState(value);
  useEffect(() => setText(value), [value]);
  return (
    <Input
      value={text}
      aria-label={label}
      placeholder={label}
      onChange={(e) => setText(e.target.value)}
      onBlur={() => text !== value && onChange(text.trim())}
      onPressEnter={() => onChange(text.trim())}
      autoComplete="address-level2"
    />
  );
};

const GymsPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['status', 'city', 'search', 'sort'] as const);
  const filtered = !!(values.status || values.city || values.search);
  const query = usePagedQuery<GymListItem>({
    queryKey: [...keys.gyms, values],
    fetchPage: (p) => api.gyms({ status: values.status, city: values.city, search: values.search, sort: values.sort || undefined, page: p }),
    page,
    accumulate: compact,
  });

  // A hand-edited URL with a bad filter: reset the filters (Design.md 8.2 Gyms errors)
  useEffect(() => {
    if (query.error && toApiError(query.error).code === 'VALIDATION_ERROR') {
      toast.error(t('platform.gyms.badFilter'));
      set({ status: null, city: null, search: null, sort: null });
    }
  }, [query.error, set, t]);

  const clear = () => set({ status: null, city: null, search: null });
  const { search } = useLocation();
  const addButton = (
    <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate(`new${search}`)}>
      {t('platform.addGym.action')}
    </Button>
  );

  return (
    <div className="pp-page">
      <PageHeader title={t('platform.gyms.title')} actions={compact ? undefined : addButton} />
      <FilterBar
        search={{ value: values.search, onChange: (v) => set({ search: v }), placeholder: t('platform.gyms.search'), label: t('platform.gyms.searchLabel') }}
        values={values}
        onApply={set}
        filters={[
          {
            key: 'status',
            label: t('platform.gyms.status'),
            chip: (v) => t(`statusNames.${v}`),
            render: (value, onChange) => (
              <div className="pp-scroll-x">
                <Segmented
                  value={value}
                  onChange={(v) => onChange(String(v))}
                  options={[{ value: '', label: t('filters.all') }, ...STATUSES.map((s) => ({ value: s, label: t(`statusNames.${s}`) }))]}
                />
              </div>
            ),
          },
          { key: 'city', label: t('platform.gyms.city'), render: (value, onChange) => <CityInput value={value} onChange={onChange} label={t('platform.gyms.city')} /> },
          {
            key: 'sort',
            label: t('platform.gyms.sort'),
            chip: (v) => t(`platform.gyms.sorts.${v.replace(',', '_')}`),
            render: (value, onChange) => (
              <Select
                className="pp-filter-select"
                value={value || SORTS[0]}
                onChange={(v) => onChange(v === SORTS[0] ? '' : v)}
                aria-label={t('platform.gyms.sort')}
                options={SORTS.map((s) => ({ value: s, label: t(`platform.gyms.sorts.${s.replace(',', '_')}`) }))}
              />
            ),
          },
        ]}
      />
      <DataTable<GymListItem>
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        caption={t('platform.gyms.title')}
        onRowClick={(row) => navigate(`/platform/gyms/${row.id}`)}
        empty={
          filtered
            ? { title: t('platform.gyms.emptyFiltered'), action: <Button onClick={clear}>{t('platform.common.clearFilters')}</Button> }
            : { title: t('platform.gyms.empty') }
        }
        mobileRender={(row) => (
          <ListCard
            to={`/platform/gyms/${row.id}`}
            title={<span title={row.name}>{row.name}</span>}
            status={<StatusTag status={row.status ?? 'PENDING'} />}
            meta={[row.gymCode, row.city].filter(Boolean).join(' · ')}
            keyValue={[
              row.currentPlanName ? t('platform.gyms.paidUntil', { plan: row.currentPlanName, date: formatDate(row.paidUntil) }) : t('platform.gyms.noPlan'),
              t('platform.gyms.branchCount', { count: (row as GymRow).branchCount ?? 0 }),
              t('platform.gyms.membersOf', { active: (row as GymRow).activeMembers ?? 0, total: (row as GymRow).totalMembers ?? 0 }),
            ].join(' · ')}
          />
        )}
        columns={[
          { title: t('platform.gyms.col.code'), dataIndex: 'gymCode', render: (v?: string) => v ?? '-' },
          {
            title: t('platform.gyms.col.name'),
            dataIndex: 'name',
            render: (v: string, row) => (
              <Link to={`/platform/gyms/${row.id}`} onClick={(e) => e.stopPropagation()} className="pp-truncate" title={v}>
                {v}
              </Link>
            ),
          },
          { title: t('platform.gyms.col.owner'), dataIndex: 'ownerName' },
          { title: t('platform.gyms.col.city'), dataIndex: 'city' },
          { title: t('platform.gyms.col.branches'), dataIndex: 'branchCount', align: 'right', render: (v?: number) => v ?? 0 },
          {
            title: t('platform.gyms.col.members'),
            key: 'members',
            align: 'right',
            render: (_: unknown, row: GymRow) => t('platform.gyms.membersOf', { active: row.activeMembers ?? 0, total: row.totalMembers ?? 0 }),
          },
          { title: t('platform.gyms.col.plan'), dataIndex: 'currentPlanName', render: (v?: string) => v ?? t('platform.gyms.noPlan') },
          { title: t('platform.gyms.col.paidUntil'), dataIndex: 'paidUntil', render: (v?: string) => formatDate(v) },
          { title: t('platform.gyms.col.status'), dataIndex: 'status', render: (v: string) => <StatusTag status={v} /> },
        ]}
      />
      {compact && <StickyActionBar>{addButton}</StickyActionBar>}
      <Outlet />
    </div>
  );
};

export default GymsPage;
