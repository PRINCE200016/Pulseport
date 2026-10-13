import { Link } from 'react-router-dom';
import { Table } from 'antd';
import { useQuery } from '@tanstack/react-query';
import dayjs from 'dayjs';
import { useTranslation } from 'react-i18next';
import { StatusTag } from '../../components/StatusTag';
import { EmptyState, ListCard, PageHeader, PageSkeleton, Section, StatCard, StatGrid } from '../../components/ui/Page';
import { QueryError, useIsCompact } from '../../components/ui/data';
import { FilterBar } from '../../components/ui/controls';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDate, formatDay, formatNumber } from '../../utils/format';
import { TrendChart } from '../staff/components';
import { api, keys, type AiUsageReport } from './api';
import { DateFilter, GymPicker } from './shared';
import './platform.css';

/** Longest range the server accepts, both ends included. */
export const MAX_RANGE_DAYS = 92;

type GymRow = NonNullable<AiUsageReport['gyms']>[number];

/** Why a from-to range would be refused (the server's rule), or null; an open end uses the server default. */
export const rangeIssue = (from?: string, to?: string): 'endBeforeStart' | 'tooLong' | null => {
  if (!from || !to) return null;
  if (to < from) return 'endBeforeStart';
  return dayjs(to).diff(dayjs(from), 'day') + 1 > MAX_RANGE_DAYS ? 'tooLong' : null;
};

/** Pulse Buddy usage per gym and day for the Platform Admin (spec 9.5 GET /platform/ai-usage, M6.1). */
const AiUsagePage = () => {
  const { t } = useTranslation();
  const compact = useIsCompact();
  const { values, set } = useUrlState(['from', 'to', 'gymId'] as const);
  const issue = rangeIssue(values.from, values.to);
  const report = useQuery({
    queryKey: [...keys.aiUsage, values],
    queryFn: () => api.aiUsage({ from: values.from || undefined, to: values.to || undefined, gymId: values.gymId || undefined }),
    enabled: !issue,
  });
  const gymName = useQuery({ queryKey: keys.gym(values.gymId), queryFn: () => api.gym(values.gymId), enabled: !!values.gymId });

  const header = <PageHeader title={t('platform.aiUsage.title')} subtitle={t('platform.aiUsage.subtitle')} />;
  const filters = (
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
        { key: 'from', label: t('platform.audit.from'), chip: (v) => t('platform.audit.fromChip', { date: formatDate(v) }), render: (v, onChange) => <DateFilter value={v} onChange={onChange} label={t('platform.audit.from')} /> },
        { key: 'to', label: t('platform.audit.to'), chip: (v) => t('platform.audit.toChip', { date: formatDate(v) }), render: (v, onChange) => <DateFilter value={v} onChange={onChange} label={t('platform.audit.to')} /> },
      ]}
    />
  );

  let body;
  if (issue) {
    body = (
      <p className="pp-field__error" role="alert">
        {issue === 'endBeforeStart' ? t('platform.audit.badRange') : t('platform.aiUsage.tooLong', { count: MAX_RANGE_DAYS })}
      </p>
    );
  } else if (report.isLoading) {
    body = <PageSkeleton variant="dashboard" />;
  } else if (report.error || !report.data) {
    body = <QueryError error={report.error} onRetry={() => void report.refetch()} />;
  } else {
    const r = report.data;
    const days = r.days ?? [];
    const busiest = days.reduce<(typeof days)[number] | undefined>((best, d) => ((d.requests ?? 0) > (best?.requests ?? 0) ? d : best), undefined);
    const totals = r.totals ?? {};
    const gyms = r.gyms ?? [];
    body = (
      <>
        <p className="pp-muted pp-flush">
          {t('platform.aiUsage.range', { from: formatDate(r.from), to: formatDate(r.to) })} · {t('platform.aiUsage.cap', { cap: formatNumber(r.globalDailyCap) })}
        </p>
        <StatGrid>
          <StatCard label={t('platform.aiUsage.requests')} value={formatNumber(totals.requests ?? 0)} />
          <StatCard label={t('platform.aiUsage.members')} value={formatNumber(totals.members ?? 0)} />
          <StatCard label={t('platform.aiUsage.gyms')} value={formatNumber(totals.gyms ?? 0)} />
          <StatCard label={t('platform.aiUsage.tokens')} value={formatNumber(totals.tokens ?? 0)} />
        </StatGrid>
        <Section title={t('platform.aiUsage.perDay')} id="pp-ai-days">
          <TrendChart
            data={days.map((d) => ({ date: d.date, value: d.requests ?? 0 }))}
            colorVar="--pp-pulse"
            label={t('platform.aiUsage.requests')}
            formatTick={(iso) => (days.length > 31 ? dayjs(iso).format('D/M') : String(dayjs(iso).date()))}
            summary={
              busiest
                ? t('platform.aiUsage.daySummary', { total: formatNumber(totals.requests ?? 0), date: formatDay(busiest.date), count: busiest.requests ?? 0, max: formatNumber(busiest.requests ?? 0) })
                : t('platform.aiUsage.noUsage')
            }
          />
        </Section>
        <Section title={t('platform.aiUsage.byGym')} id="pp-ai-gyms">
          {!gyms.length ? (
            <EmptyState title={t('platform.aiUsage.noUsage')} />
          ) : compact ? (
            <div className="pp-card-list__items">
              {gyms.map((g) => (
                <ListCard
                  key={g.gymId}
                  to={`/platform/gyms/${g.gymId}`}
                  title={<span title={g.name}>{g.name}</span>}
                  status={g.status && <StatusTag status={g.status} />}
                  meta={t('platform.aiUsage.cardMeta', { requests: formatNumber(g.requests ?? 0), members: formatNumber(g.members ?? 0), count: g.members ?? 0 })}
                  keyValue={t('platform.aiUsage.lastUsed', { date: formatDate(g.lastUsedOn) })}
                />
              ))}
            </div>
          ) : (
            <Table<GymRow>
              rowKey="gymId"
              dataSource={gyms}
              pagination={false}
              size="middle"
              columns={[
                { title: t('platform.aiUsage.gym'), dataIndex: 'name', render: (name: string, g) => <Link to={`/platform/gyms/${g.gymId}`}>{name}</Link> },
                { title: t('platform.gyms.col.status'), dataIndex: 'status', render: (s: GymRow['status']) => s && <StatusTag status={s} /> },
                { title: t('platform.aiUsage.requests'), dataIndex: 'requests', align: 'right', render: (v: number) => <span className="pp-tabular">{formatNumber(v)}</span> },
                { title: t('platform.aiUsage.members'), dataIndex: 'members', align: 'right', render: (v: number) => <span className="pp-tabular">{formatNumber(v)}</span> },
                { title: t('platform.aiUsage.tokens'), dataIndex: 'tokens', align: 'right', render: (v: number) => <span className="pp-tabular">{formatNumber(v)}</span> },
                { title: t('platform.aiUsage.lastUsedCol'), dataIndex: 'lastUsedOn', render: (v: string) => <span className="pp-tabular">{formatDate(v)}</span> },
              ]}
            />
          )}
        </Section>
      </>
    );
  }

  return (
    <div className="pp-page">
      {header}
      {filters}
      {body}
    </div>
  );
};

export default AiUsagePage;
