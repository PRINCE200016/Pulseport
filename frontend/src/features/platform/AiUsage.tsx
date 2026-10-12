import { Link } from 'react-router-dom';
import { Segmented, Table } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import dayjs from 'dayjs';
import { EmptyState, ListCard, PageHeader, PageSkeleton, Section, StatCard, StatGrid } from '../../components/ui/Page';
import { QueryError, useIsCompact } from '../../components/ui/data';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDay, formatNumber } from '../../utils/format';
import { api, keys, type AiUsageDay, type AiUsageGym } from './api';
import './platform.css';

const RANGES = ['7', '30', '90'] as const;

/** Pulse Buddy AI calls per day and per gym (M5.3, from the M6.1 plan); counts only, never content. */
const AiUsagePage = () => {
  const { t } = useTranslation();
  const compact = useIsCompact();
  const { values, set } = useUrlState(['days'] as const);
  const days = (RANGES as readonly string[]).includes(values.days) ? values.days : '30';
  const to = dayjs().format('YYYY-MM-DD');
  const from = dayjs().subtract(Number(days) - 1, 'day').format('YYYY-MM-DD');
  const query = useQuery({ queryKey: [...keys.aiUsage, days], queryFn: () => api.aiUsage(from, to) });
  const report = query.data;

  const content = () => {
    if (query.isLoading) return <PageSkeleton variant="dashboard" />;
    if (query.error || !report) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
    const dayRows = [...(report.days ?? [])].reverse();
    const gyms = report.gyms ?? [];
    const cap = report.globalDailyCap ?? 0;
    const today = report.todayCalls ?? 0;
    return (
      <>
        <StatGrid>
          <StatCard label={t('platform.aiUsage.today')} value={`${formatNumber(today)} / ${formatNumber(cap)}`}
            tone={cap > 0 && today >= cap * 0.8 ? 'attention' : 'neutral'} />
          <StatCard label={t('platform.aiUsage.requests')} value={formatNumber(report.totalRequests ?? 0)} />
          <StatCard label={t('platform.aiUsage.recaps')} value={formatNumber(report.totalRecaps ?? 0)} />
          <StatCard label={t('platform.aiUsage.tokens')} value={formatNumber(report.totalTokens ?? 0)} />
        </StatGrid>

        <Section title={t('platform.aiUsage.byGym')}>
          {!gyms.length ? (
            <EmptyState title={t('platform.aiUsage.empty')} />
          ) : compact ? (
            <div className="pp-card-list__items">
              {gyms.map((g) => (
                <ListCard key={g.gymId} to={`/platform/gyms/${g.gymId}`} title={g.gymName} meta={g.gymCode ?? undefined}
                  keyValue={t('platform.aiUsage.gymLine', { requests: formatNumber(g.requests ?? 0), members: formatNumber(g.members ?? 0) })} />
              ))}
            </div>
          ) : (
            <Table<AiUsageGym>
              className="pp-data-table"
              rowKey="gymId"
              dataSource={gyms}
              pagination={false}
              columns={[
                { title: t('platform.aiUsage.gym'), dataIndex: 'gymName', render: (v: string, g) => <Link to={`/platform/gyms/${g.gymId}`}>{v}</Link> },
                { title: t('platform.aiUsage.requests'), dataIndex: 'requests', align: 'right', render: num },
                { title: t('platform.aiUsage.recaps'), dataIndex: 'recaps', align: 'right', render: num },
                { title: t('platform.aiUsage.members'), dataIndex: 'members', align: 'right', render: num },
                { title: t('platform.aiUsage.tokens'), dataIndex: 'tokens', align: 'right', render: num },
              ]}
            />
          )}
        </Section>

        <Section title={t('platform.aiUsage.byDay')}>
          {!dayRows.length ? (
            <EmptyState title={t('platform.aiUsage.empty')} />
          ) : compact ? (
            <div className="pp-card-list__items">
              {dayRows.map((d) => (
                <ListCard key={d.date} title={formatDay(d.date)}
                  keyValue={t('platform.aiUsage.dayLine', { requests: formatNumber(d.requests ?? 0), recaps: formatNumber(d.recaps ?? 0) })} />
              ))}
            </div>
          ) : (
            <Table<AiUsageDay>
              className="pp-data-table"
              rowKey="date"
              dataSource={dayRows}
              pagination={false}
              columns={[
                { title: t('platform.aiUsage.date'), dataIndex: 'date', render: (v: string) => formatDay(v) },
                { title: t('platform.aiUsage.requests'), dataIndex: 'requests', align: 'right', render: num },
                { title: t('platform.aiUsage.recaps'), dataIndex: 'recaps', align: 'right', render: num },
                { title: t('platform.aiUsage.members'), dataIndex: 'members', align: 'right', render: num },
                { title: t('platform.aiUsage.tokens'), dataIndex: 'tokens', align: 'right', render: num },
              ]}
            />
          )}
        </Section>
      </>
    );
  };

  return (
    <div className="pp-page">
      <PageHeader title={t('platform.aiUsage.title')} subtitle={t('platform.aiUsage.subtitle')} />
      <Segmented
        value={days}
        onChange={(v) => set({ days: v === '30' ? null : String(v) })}
        options={RANGES.map((r) => ({ value: r, label: t('platform.aiUsage.lastDays', { count: Number(r) }) }))}
        aria-label={t('platform.aiUsage.period')}
      />
      {content()}
    </div>
  );
};

const num = (v?: number) => <span className="pp-tabular">{formatNumber(v ?? 0)}</span>;

export default AiUsagePage;
