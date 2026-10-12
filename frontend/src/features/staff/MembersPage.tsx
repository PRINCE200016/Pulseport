import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { Button, Segmented, Select, type TableColumnsType } from 'antd';
import { PlusOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { http, type Page } from '../../api/http';
import { ListCard, PageHeader } from '../../components/ui/Page';
import { DataTable, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { FilterBar, StickyActionBar } from '../../components/ui/controls';
import { StatusTag } from '../../components/StatusTag';
import { useUrlState } from '../../hooks/useUrlState';
import { staffKeys, useStaff, type MemberListItem } from './api';
import { BranchScope, MembershipTag, PhoneLink } from './components';
import './staff.css';

const STATES = ['', 'ACTIVE', 'EXPIRING', 'EXPIRED'] as const;

/** Members list (Design.md 8.4): search, coverage chips and account status, all in the URL. */
export const MembersPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { isOwner, base } = useStaff();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['search', 'membershipState', 'status', 'branchId'] as const);
  const { search } = useLocation();

  const query = usePagedQuery({
    queryKey: staffKeys.members(values),
    fetchPage: (p) => http.get<Page<MemberListItem>>('/manage/members', { ...values, page: p }),
    page,
    accumulate: compact,
  });

  const coverage = (row: MemberListItem) =>
    row.status === 'INACTIVE' ? <StatusTag status="INACTIVE" /> : <MembershipTag state={row.membershipState} />;
  // The tag already says Expired; the key value adds only the days left
  const keyValue = (row: MemberListItem) =>
    row.daysLeft == null ? null : row.daysLeft === 0 ? t('staff.days.today') : t('staff.days.left', { count: row.daysLeft });

  const columns: TableColumnsType<MemberListItem> = [
    { title: t('staff.members.code'), dataIndex: 'memberCode' },
    { title: t('staff.members.name'), dataIndex: 'fullName', ellipsis: true },
    { title: t('staff.members.phone'), dataIndex: 'phone', render: (phone: string) => <PhoneLink phone={phone} /> },
    ...(isOwner ? [{ title: t('staff.members.branch'), dataIndex: 'branchName' }] : []),
    { title: t('staff.members.plan'), dataIndex: 'currentPlanName', render: (v?: string) => v ?? '-' },
    { title: t('staff.members.coverage'), key: 'coverage', render: (_, row) => <span className="pp-staff-inline">{coverage(row)} {keyValue(row)}</span> },
    { title: t('staff.members.account'), dataIndex: 'status', render: (status: string) => <StatusTag status={status} /> },
  ];

  const empty = values.search
    ? { title: t('staff.members.noMatch', { q: values.search }) }
    : {
        title: t('staff.members.empty'),
        action: (
          <Link className="pp-button-link pp-pressable" to={`${base}/import`}>
            {t('nav.bulkImport')}
          </Link>
        ),
      };

  const addButton = (
    <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate(`new${search}`)}>
      {t('staff.add.action')}
    </Button>
  );

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.members.title')} actions={compact ? undefined : addButton} />
      <BranchScope />
      <FilterBar
        search={{ value: values.search, onChange: (search) => set({ search }), placeholder: t('staff.members.search'), label: t('staff.members.searchLabel') }}
        values={values}
        onApply={set}
        filters={[
          {
            key: 'status',
            label: t('staff.members.account'),
            chip: (v) => t(`statusNames.${v}`),
            render: (value, onChange) => (
              <Select
                value={value}
                onChange={onChange}
                options={[
                  { value: '', label: t('filters.all') },
                  { value: 'ACTIVE', label: t('statusNames.ACTIVE') },
                  { value: 'INACTIVE', label: t('statusNames.INACTIVE') },
                ]}
              />
            ),
          },
        ]}
      />
      <div className="pp-staff-segmented">
        <Segmented
          value={values.membershipState}
          onChange={(v) => set({ membershipState: String(v) || null })}
          options={STATES.map((s) => ({ value: s, label: s ? t(`staff.coverage.${s}`) : t('filters.all') }))}
          aria-label={t('staff.members.coverage')}
        />
      </div>
      <DataTable<MemberListItem>
        columns={columns}
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        onRowClick={(row) => navigate(`${base}/members/${row.id}`)}
        caption={t('staff.members.title')}
        empty={empty}
        mobileRender={(row) => (
          <ListCard
            to={`${base}/members/${row.id}`}
            title={<span title={row.fullName}>{row.fullName}</span>}
            status={coverage(row)}
            meta={[row.memberCode, row.currentPlanName, isOwner ? row.branchName : null].filter(Boolean).join(' · ')}
            keyValue={keyValue(row)}
            actions={<PhoneLink phone={row.phone} name={row.fullName} icon />}
          />
        )}
      />
      {compact && <StickyActionBar>{addButton}</StickyActionBar>}
      <Outlet />
    </div>
  );
};
