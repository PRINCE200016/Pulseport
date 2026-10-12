import { Link, useNavigate } from 'react-router-dom';
import { Select, Tag } from 'antd';
import { CloseOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page, type Schemas } from '../../api/http';
import { ListCard, PageHeader } from '../../components/ui/Page';
import { DataTable, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { FilterBar } from '../../components/ui/controls';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDateTime, formatDay } from '../../utils/format';
import { ownerApi, ownerKeys } from './api';
import './owner.css';

type Transfer = Schemas['MemberTransferDto'];

/** /owner/transfers (13.2.15): branch moves, newest first; branch (either side) and member filters in the URL. */
export const TransfersPage = () => {
  const { t } = useTranslation();
  const compact = useIsCompact();
  const navigate = useNavigate();
  const { values, page, set } = useUrlState(['branchId', 'memberId'] as const);
  const branches = useQuery({ queryKey: [...ownerKeys.branches, 'all'], queryFn: ownerApi.allBranches, staleTime: 5 * 60_000 });
  const branchName = (id: string) => branches.data?.items.find((b) => String(b.id) === id)?.name ?? id;

  const query = usePagedQuery({
    queryKey: ['owner', 'transfers', values.branchId, values.memberId],
    fetchPage: (p) =>
      http.get<Page<Transfer>>('/owner/transfers', { branchId: values.branchId, memberId: values.memberId, page: p, sort: 'transferredAt,desc' }),
    page,
    accumulate: compact,
  });
  const memberName = values.memberId ? query.items[0]?.memberName : undefined;
  const route = (r: Transfer) => t('owner.transfers.route', { from: r.fromBranchName, to: r.toBranchName });

  return (
    <div className="pp-page">
      <PageHeader title={t('owner.transfers.title')} />
      <FilterBar
        filters={[
          {
            key: 'branchId',
            label: t('owner.transfers.branch'),
            chip: branchName,
            render: (value, onChange) => (
              <Select
                value={value}
                onChange={onChange}
                className="pp-transfer-filter"
                aria-label={t('owner.transfers.branch')}
                popupMatchSelectWidth={false}
                options={[
                  { value: '', label: t('owner.transfers.allBranches') },
                  ...(branches.data?.items ?? []).map((b) => ({ value: String(b.id), label: b.name })),
                ]}
              />
            ),
          },
        ]}
        values={values}
        onApply={set}
      />
      {values.memberId && (
        <div className="pp-filter-bar__chips">
          <Tag closable onClose={() => set({ memberId: null })} closeIcon={<CloseOutlined aria-label={t('owner.transfers.clearMember')} />}>
            {memberName ? t('owner.transfers.memberChip', { name: memberName }) : t('owner.transfers.oneMember')}
          </Tag>
        </div>
      )}
      <DataTable<Transfer>
        rowKey="id"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        caption={t('owner.transfers.title')}
        onRowClick={(r) => navigate(`/owner/members/${r.memberId}`)}
        empty={{ title: values.branchId || values.memberId ? t('owner.transfers.emptyFiltered') : t('owner.transfers.empty') }}
        columns={[
          { title: t('owner.transfers.when'), dataIndex: 'transferredAt', render: (v: string) => formatDateTime(v) },
          {
            title: t('owner.transfers.member'),
            dataIndex: 'memberName',
            render: (v: string, r) => (
              <Link to={`/owner/members/${r.memberId}`} onClick={(e) => e.stopPropagation()}>
                {v}
              </Link>
            ),
          },
          { title: t('owner.transfers.code'), dataIndex: 'memberCode' },
          { title: t('owner.transfers.move'), key: 'route', render: (_: unknown, r) => route(r) },
          { title: t('owner.transfers.reason'), dataIndex: 'reason', ellipsis: true },
          { title: t('owner.transfers.by'), dataIndex: 'transferredByName' },
        ]}
        mobileRender={(r) => (
          <ListCard
            to={`/owner/members/${r.memberId}`}
            title={<span title={r.memberName}>{r.memberName}</span>}
            meta={`${r.memberCode} · ${formatDay(r.transferredAt)}`}
            keyValue={route(r)}
          />
        )}
      />
    </div>
  );
};
