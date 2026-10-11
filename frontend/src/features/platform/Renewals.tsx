import { Link, useNavigate } from 'react-router-dom';
import { Button, Segmented } from 'antd';
import { useTranslation } from 'react-i18next';
import { StatusTag } from '../../components/StatusTag';
import { ListCard, PageHeader } from '../../components/ui/Page';
import { DataTable, useIsCompact, usePagedQuery } from '../../components/ui/data';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDate } from '../../utils/format';
import { api, keys, type RenewalDue } from './api';
import { DaysLeft, RowActions, TelLink } from './shared';
import './platform.css';

const DAY_OPTIONS = ['7', '15', '30'];

/** RenewalRow (Design.md 7.3): gym, plan, end date, days-left tag; call and renew in the action sheet. */
export const RenewalCard = ({ row }: { row: RenewalDue }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  return (
    <ListCard
      to={`/platform/gyms/${row.gymId}`}
      title={<span title={row.gymName}>{row.gymName}</span>}
      status={<StatusTag status={row.gymStatus ?? 'ACTIVE'} />}
      meta={`${row.planName ?? '-'} · ${t('platform.renewals.ends', { date: formatDate(row.endDate) })}`}
      keyValue={<DaysLeft days={row.daysLeft ?? 0} />}
      actions={
        <RowActions title={row.gymName ?? ''}>
          <Button block size="large" type="primary" onClick={() => navigate(`/platform/gyms/${row.gymId}/renew`)}>
            {t('platform.renew.action')}
          </Button>
          {row.phone && (
            <Button block size="large" href={`tel:${row.phone}`}>
              {t('platform.renewals.callOwner', { name: row.ownerName, phone: row.phone })}
            </Button>
          )}
        </RowActions>
      }
    />
  );
};

const RenewalsPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const compact = useIsCompact();
  const { values, page, set } = useUrlState(['days'] as const);
  const days = DAY_OPTIONS.includes(values.days) ? values.days : '15';
  const query = usePagedQuery<RenewalDue>({
    queryKey: [...keys.renewals, days],
    fetchPage: (p) => api.renewals(Number(days), p),
    page,
    accumulate: compact,
  });

  return (
    <div className="pp-page">
      <PageHeader title={t('platform.renewals.title')} />
      <div className="pp-scroll-x">
        <Segmented
          value={days}
          onChange={(v) => set({ days: v === '15' ? null : String(v) })}
          options={DAY_OPTIONS.map((d) => ({ value: d, label: t('platform.renewals.nextDays', { count: Number(d) }) }))}
          aria-label={t('platform.renewals.window')}
        />
      </div>
      <DataTable<RenewalDue>
        rowKey="gymId"
        query={query}
        page={page}
        onPageChange={(p) => set({ page: p })}
        caption={t('platform.renewals.title')}
        mobileRender={(row) => <RenewalCard row={row} />}
        onRowClick={(row) => navigate(`/platform/gyms/${row.gymId}`)}
        empty={{ title: t('platform.renewals.empty', { count: Number(days) }) }}
        columns={[
          {
            title: t('platform.gyms.col.gym'),
            key: 'gym',
            render: (_, row) => (
              <span className="pp-cell-stack">
                <Link to={`/platform/gyms/${row.gymId}`} onClick={(e) => e.stopPropagation()}>
                  {row.gymName}
                </Link>
                <span className="pp-muted">{row.gymCode}</span>
              </span>
            ),
          },
          { title: t('platform.gyms.col.plan'), dataIndex: 'planName' },
          { title: t('platform.renewals.col.endDate'), dataIndex: 'endDate', render: (v: string) => formatDate(v) },
          { title: t('platform.renewals.col.daysLeft'), dataIndex: 'daysLeft', render: (v: number) => <DaysLeft days={v} /> },
          { title: t('platform.renewals.col.owner'), key: 'owner', render: (_, row) => <span className="pp-cell-stack">{row.ownerName}<TelLink phone={row.phone} /></span> },
          { title: t('platform.gyms.col.status'), dataIndex: 'gymStatus', render: (v: string) => <StatusTag status={v} /> },
          {
            title: <span className="pp-visually-hidden">{t('platform.common.actions')}</span>,
            key: 'actions',
            render: (_, row) => (
              <Button
                onClick={(e) => {
                  e.stopPropagation();
                  navigate(`/platform/gyms/${row.gymId}/renew`);
                }}
              >
                {t('platform.renew.action')}
              </Button>
            ),
          },
        ]}
      />
    </div>
  );
};

export default RenewalsPage;
