import { useNavigate } from 'react-router-dom';
import { Segmented, type TableColumnsType } from 'antd';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { ListCard, PageHeader } from '../../components/ui/Page';
import { DataTable, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDate } from '../../utils/format';
import { staffKeys, useStaff, type InactiveMember } from './api';
import { BranchScope, PhoneLink } from './components';
import './staff.css';

const WINDOWS = ['7', '14', '30'] as const;

/**
 * Active members with no log and no check-in for 7, 14 or 30 days (Design.md 13.2.14), so the
 * front desk can call them. The window and scope live in the URL.
 */
export const InactiveMembersPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { isOwner, base } = useStaff();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['days', 'branchId'] as const);
  const days = (WINDOWS as readonly string[]).includes(values.days) ? values.days : '7';

  const query = usePagedQuery({
    queryKey: staffKeys.inactive({ days, branchId: values.branchId }),
    fetchPage: (p) => http.get<Page<InactiveMember>>('/manage/inactive-members', { days, branchId: values.branchId, page: p }),
    page,
    accumulate: compact,
  });

  const lastActive = (row: InactiveMember) => t('staff.inactive.lastActive', { date: formatDate(row.lastActiveDate) });
  const idle = (row: InactiveMember) => t('staff.inactive.daysInactive', { count: row.daysInactive ?? 0 });

  const columns: TableColumnsType<InactiveMember> = [
    { title: t('staff.members.code'), dataIndex: 'memberCode' },
    { title: t('staff.members.name'), dataIndex: 'fullName', ellipsis: true },
    { title: t('staff.members.phone'), dataIndex: 'phone', render: (phone: string) => <PhoneLink phone={phone} /> },
    ...(isOwner ? [{ title: t('staff.members.branch'), dataIndex: 'branchName' }] : []),
    { title: t('staff.inactive.lastActiveCol'), dataIndex: 'lastActiveDate', render: (v: string) => formatDate(v) },
    { title: t('staff.inactive.idleCol'), dataIndex: 'daysInactive', align: 'right', render: (_, row) => idle(row) },
  ];

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.inactive.title')} subtitle={t('staff.inactive.subtitle')} />
      <BranchScope />
      <div className="pp-staff-segmented">
        <Segmented
          value={days}
          onChange={(v) => set({ days: v === '7' ? null : String(v) })}
          options={WINDOWS.map((d) => ({ value: d, label: t('staff.inactive.window', { count: Number(d) }) }))}
          aria-label={t('staff.inactive.windowLabel')}
        />
      </div>
      <DataTable<InactiveMember>
        columns={columns}
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        onRowClick={(row) => navigate(`${base}/members/${row.id}`)}
        caption={t('staff.inactive.title')}
        empty={{ title: t('staff.inactive.empty', { count: Number(days) }) }}
        mobileRender={(row) => (
          <ListCard
            to={`${base}/members/${row.id}`}
            title={<span title={row.fullName}>{row.fullName}</span>}
            status={<span className="pp-status-tag pp-status-tag--warning"><span className="pp-status-tag__dot" aria-hidden="true" />{idle(row)}</span>}
            meta={[row.memberCode, isOwner ? row.branchName : null].filter(Boolean).join(' · ')}
            keyValue={lastActive(row)}
            actions={<PhoneLink phone={row.phone} name={row.fullName} icon />}
          />
        )}
      />
    </div>
  );
};
