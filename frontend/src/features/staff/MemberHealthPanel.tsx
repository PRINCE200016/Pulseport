import { useState } from 'react';
import { Segmented } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../api/http';
import { EmptyState, PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { StatusBanner } from '../../components/StatusBanner';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDay, formatMinutes, formatNumber, isoToday, NBSP } from '../../utils/format';
import { addDays, staffKeys, type MemberDetail, type MemberHealth } from './api';
import { TrendChart } from './components';
import './staff.css';

const RANGES = ['7', '30', '90'] as const;
const METRICS = [
  { key: 'steps', color: '--pp-pulse' },
  { key: 'waterGlasses', color: '--pp-water' },
  { key: 'caloriesBurned', color: '--pp-turmeric' },
  { key: 'workoutMinutes', color: '--pp-primary' },
] as const;
type Metric = (typeof METRICS)[number]['key'];

/**
 * Staff view of a member's activity (Design.md 7.3). Sleep appears only as an average: the API never
 * returns per-day sleep to staff (D14), and nothing here reads it.
 */
export const MemberHealthPanel = ({ memberId, member }: { memberId: string; member: MemberDetail }) => {
  const { t } = useTranslation();
  const { values, set } = useUrlState(['range'] as const);
  const range = (RANGES as readonly string[]).includes(values.range) ? values.range : '30';
  const [metric, setMetric] = useState<Metric>('steps');
  const to = isoToday();
  const from = addDays(to, 1 - Number(range));
  const consent = member.profile?.healthDataConsent;

  const health = useQuery({
    queryKey: staffKeys.health(memberId, from, to),
    queryFn: () => http.get<MemberHealth>(`/manage/members/${memberId}/health`, { from, to }),
    enabled: !!consent,
  });

  const rangeControl = (
    <Segmented
      value={range}
      onChange={(v) => set({ range: v === '30' ? null : String(v) })}
      options={RANGES.map((r) => ({ value: r, label: t('staff.health.days', { count: Number(r) }) }))}
      aria-label={t('staff.health.range')}
    />
  );

  if (!consent) return <StatusBanner tone="info">{t('staff.health.noConsent', { name: member.fullName })}</StatusBanner>;

  const body = () => {
    if (health.isLoading) return <PageSkeleton variant="dashboard" />;
    if (health.error || !health.data) return <QueryError error={health.error} onRetry={() => void health.refetch()} />;
    const h = health.data;
    const a = h.averages ?? {};
    if (!a.loggedDays) return <EmptyState title={t('staff.health.empty')} />;
    const unit = t(`staff.health.unit.${metric}`);
    const series = (h.days ?? []).map((d) => ({ date: d.date, value: d.logged ? d[metric] ?? 0 : null }));
    const color = METRICS.find((m) => m.key === metric)!.color;
    return (
      <>
        <Section title={t('staff.health.averages')} id="pp-health-avg">
          <dl className="pp-staff-averages">
            {[
              ['loggedDays', t('staff.health.loggedDays', { count: a.loggedDays, value: formatNumber(a.loggedDays) })],
              ['steps', `${formatNumber(a.steps)}${NBSP}${t('staff.health.unit.steps')}`],
              ['sleep', formatMinutes(a.sleepMinutes)],
              ['water', `${formatNumber(a.waterGlasses)}${NBSP}${t('staff.health.unit.waterGlasses')}`],
              ['calories', `${formatNumber(a.caloriesBurned)}${NBSP}${t('staff.health.unit.caloriesBurned')}`],
              ['workout', `${formatNumber(a.workoutMinutes)}${NBSP}${t('staff.health.unit.workoutMinutes')}`],
            ].map(([key, value]) => (
              <div key={key}>
                <dt>{t(`staff.health.avg.${key}`)}</dt>
                <dd className="pp-stat">{value}</dd>
              </div>
            ))}
          </dl>
          <p className="pp-staff-caption">{t('staff.health.sleepPrivate')}</p>
        </Section>

        <Section title={t('staff.health.perDay')} id="pp-health-chart">
          <div className="pp-staff-segmented">
            <Segmented
              value={metric}
              onChange={(v) => setMetric(v as Metric)}
              options={METRICS.map((m) => ({ value: m.key, label: t(`staff.health.metric.${m.key}`) }))}
              aria-label={t('staff.health.metricLabel')}
            />
          </div>
          <TrendChart
            data={series}
            colorVar={color}
            label={t(`staff.health.metric.${metric}`)}
            unit={unit}
            summary={t('staff.health.summary', { metric: t(`staff.health.metric.${metric}`), value: formatNumber(a[metric]), unit })}
          />
        </Section>

        {!!h.weights?.length && (
          <Section title={t('staff.health.weight')} id="pp-health-weight">
            <TrendChart
              kind="line"
              data={h.weights.map((w) => ({ date: w.date, value: w.weightKg }))}
              colorVar="--pp-primary"
              label={t('staff.health.weight')}
              unit="kg"
              summary={t('staff.health.weightSummary', {
                value: formatNumber(h.weights[h.weights.length - 1]!.weightKg, { maximumFractionDigits: 1 }),
                date: formatDay(h.weights[h.weights.length - 1]!.date),
              })}
            />
          </Section>
        )}

        <Section title={t('staff.health.workouts')} id="pp-health-workouts">
          {h.recentWorkouts?.length ? (
            <ul className="pp-staff-rows">
              {h.recentWorkouts.map((w) => (
                <li key={w.id}>
                  <span className="pp-staff-truncate">{w.workoutTypeName}</span>
                  <span className="pp-muted">
                    {formatDay(w.date)} · {formatNumber(w.durationMinutes)}
                    {NBSP}
                    {t('staff.health.unit.workoutMinutes')}
                  </span>
                </li>
              ))}
            </ul>
          ) : (
            <p className="pp-muted">{t('staff.health.noWorkouts')}</p>
          )}
        </Section>
      </>
    );
  };

  return (
    <>
      <div className="pp-staff-segmented">{rangeControl}</div>
      {body()}
    </>
  );
};
