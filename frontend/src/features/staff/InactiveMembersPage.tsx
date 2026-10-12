import { Segmented, type TableColumnsType } from 'antd';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { PageHeader, ListCard } from '../../components/ui/Page';
import { DataTable, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDay, formatNumber } from '../../utils/format';
import { staffKeys, useStaff, type InactiveMember } from './api';
import { BranchScope, PhoneLink } from './components';
import './staff.css';

const DAYS = ['7', '14', '30'] as const;

/** Members with no log and no check-in for N days, to call back (13.2.14). Branch admins see their branch only. */
export const InactiveMembersPage = () => {
  const { t } = useTranslation();
  const { isOwner, base } = useStaff();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['days', 'branchId'] as const);
  const days = (DAYS as readonly string[]).includes(values.days) ? values.days : '7';
  const branchId = isOwner ? values.branchId : '';

  const query = usePagedQuery({
    queryKey: staffKeys.inactive(days, branchId),
    fetchPage: (p) => http.get<Page<InactiveMember>>('/manage/inactive-members', { days, branchId, page: p, sort: 'fullName,asc' }),
    page,
    accumulate: compact,
  });

  const since = (r: InactiveMember) =>
    r.daysInactive != null ? t('staff.inactive.daysAgo', { count: r.daysInactive, value: formatNumber(r.daysInactive) }) : '';

  const columns: TableColumnsType<InactiveMember> = [
    { title: t('staff.members.code'), dataIndex: 'memberCode', className: 'pp-stat' },
    { title: t('staff.members.name'), dataIndex: 'fullName', render: (v: string) => <span className="pp-staff-truncate" title={v}>{v}</span> },
    { title: t('staff.members.phone'), dataIndex: 'phone', render: (v: string, r) => <span onClick={(e) => e.stopPropagation()}><PhoneLink phone={v} name={r.fullName} /></span> },
    ...(isOwner ? [{ title: t('staff.members.branch'), dataIndex: 'branchName' }] : []),
    { title: t('staff.inactive.lastActive'), dataIndex: 'lastActiveDate', render: (v: string) => formatDay(v) },
    { title: t('staff.inactive.inactiveFor'), dataIndex: 'daysInactive', align: 'right', render: (_: unknown, r) => since(r) },
  ];

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.inactive.title')} subtitle={t('staff.inactive.subtitle')} />
      <BranchScope />
      <div className="pp-staff-segmented">
        <Segmented
          value={days}
          onChange={(v) => set({ days: v === '7' ? null : String(v) })}
          options={DAYS.map((d) => ({ value: d, label: t('staff.inactive.range', { count: Number(d) }) }))}
          aria-label={t('staff.inactive.rangeLabel')}
        />
      </div>
      <DataTable<InactiveMember>
        columns={columns}
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        onRowClick={(r) => navigate(`${base}/members/${r.id}`)}
        caption={t('staff.inactive.title')}
        empty={{ title: t('staff.inactive.empty', { count: Number(days) }) }}
        mobileRender={(r) => (
          <ListCard
            title={<span title={r.fullName}>{r.fullName}</span>}
            to={`${base}/members/${r.id}`}
            meta={[r.memberCode, isOwner ? r.branchName : null].filter(Boolean).join(' · ')}
            keyValue={`${since(r)} · ${t('staff.inactive.lastActiveOn', { date: formatDay(r.lastActiveDate) })}`}
            actions={<PhoneLink phone={r.phone} name={r.fullName} icon />}
          />
        )}
      />
    </div>
  );
};
