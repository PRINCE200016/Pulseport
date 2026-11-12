import { FileTextOutlined } from '@ant-design/icons';
import { lazy, Suspense } from 'react';
import { Link } from 'react-router-dom';
import { Segmented, Skeleton } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../../api/http';
import { EmptyState, PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { useUrlState } from '../../../hooks/useUrlState';
import i18n from '../../../i18n/i18n';
import { formatDay, formatMinutes, formatNumber, toDate } from '../../../utils/format';
import { DEFAULT_GOALS, meKeys, useGoals, type ProgressDto } from '../api';
import { WeeklySummary } from '../components/WeeklySummary';
import '../member.css';
import '../reports/reports.css';

const ProgressCharts = lazy(() => import('../components/ProgressCharts'));

const RANGES = ['week', 'month', '3months'] as const;
type Range = (typeof RANGES)[number];

export interface ChartRow {
  date: string;
  label: string;
  logged: boolean;
  steps: number | null;
  sleepHours: number | null;
  water: number | null;
  kcal: number | null;
}

const shortDate = (iso: string) =>
  new Intl.DateTimeFormat(i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN', { day: 'numeric', month: 'short' }).format(toDate(iso));

/** A day without a log is an empty slot (null), never a zero bar (Design.md 7.2). */
export const toChartRows = (days: ProgressDto['days'] = []): ChartRow[] =>
  days.map((d) => ({
    date: d.date ?? '',
    label: shortDate(d.date ?? ''),
    logged: !!d.logged,
    steps: d.logged ? d.steps ?? null : null,
    sleepHours: d.logged && d.sleepMinutes != null ? Math.round((d.sleepMinutes / 60) * 10) / 10 : null,
    water: d.logged ? d.waterGlasses ?? null : null,
    kcal: d.logged ? d.caloriesBurned ?? null : null,
  }));

/** Progress (Design.md 8.5): averages as text, then the charts; tapping a day opens its log. */
export const ProgressPage = () => {
  const { t } = useTranslation();
  const { values, set } = useUrlState(['range'] as const);
  const range: Range = (RANGES as readonly string[]).includes(values.range) ? (values.range as Range) : 'week';
  const progress = useQuery({
    queryKey: meKeys.progress(range),
    queryFn: () => http.get<ProgressDto>('/me/progress', { range }),
    placeholderData: (previous) => previous,
  });
  const goals = useGoals().data ?? DEFAULT_GOALS;
  const data = progress.data;
  const avg = data?.averages;
  const loggedDays = avg?.loggedDays ?? 0;
  const rows = toChartRows(data?.days);
  const dash = '-';

  return (
    <div className="pp-member-page pp-progress">
      <PageHeader title={t('member.progress.title')} />
      {/* Weekly and monthly reports from Pulsy (D97) */}
      <Link to="/app/me/reports" className="pp-report-link pp-pressable">
        <FileTextOutlined aria-hidden="true" /> {t('member.reports.title')}
        <small>{t('member.reports.rowHint')}</small>
      </Link>
      <WeeklySummary />
      <Segmented
        block
        aria-label={t('member.progress.range')}
        value={range}
        onChange={(next) => set({ range: next === 'week' ? null : String(next) })}
        options={RANGES.map((r) => ({ value: r, label: t(`member.progress.ranges.${r}`) }))}
      />

      {progress.isLoading ? (
        <PageSkeleton variant="detail" />
      ) : progress.error || !data ? (
        <QueryError error={progress.error} onRetry={() => void progress.refetch()} />
      ) : loggedDays === 0 ? (
        <EmptyState
          title={t('member.progress.empty')}
          action={
            <Link to="/app/log" className="pp-pulse-button pp-pressable">
              {t('member.home.logToday')}
            </Link>
          }
        />
      ) : (
        <>
          <section className="pp-averages" aria-labelledby="pp-averages-title">
            <h2 id="pp-averages-title" className="pp-visually-hidden">
              {t('member.progress.averages')}
            </h2>
            <ul className="pp-averages__list">
              <li>
                <span className="pp-stat pp-averages__value">{formatNumber(avg?.steps)}</span> {t('member.progress.avgSteps')}
              </li>
              <li>
                <span className="pp-stat pp-averages__value">{avg?.sleepMinutes != null ? formatMinutes(avg.sleepMinutes) : dash}</span>{' '}
                {t('member.progress.avgSleep')}
              </li>
              <li>
                <span className="pp-stat pp-averages__value">{formatNumber(avg?.waterGlasses)}</span> {t('member.progress.avgWater')}
              </li>
              <li>
                <span className="pp-stat pp-averages__value">{formatNumber(avg?.caloriesBurned)}</span> {t('member.progress.avgKcal')}
              </li>
              <li>
                <span className="pp-stat pp-averages__value">{avg?.workoutMinutes != null ? formatMinutes(avg.workoutMinutes) : dash}</span>{' '}
                {t('member.progress.avgWorkout')}
              </li>
            </ul>
            <p className="pp-muted">{t('member.progress.over', { count: loggedDays })}</p>
            <ul className="pp-goal-days">
              {(['steps', 'sleep', 'water'] as const).map((key) => (
                <li key={key}>{t(`member.progress.goalDays.${key}`, { met: formatNumber(data.goalDays?.[key] ?? 0), count: loggedDays })}</li>
              ))}
            </ul>
          </section>

          <Suspense fallback={<Skeleton.Button active block style={{ height: 200 }} />}>
            <ProgressCharts
              rows={rows}
              weights={(data.weights ?? []).map((w) => ({ label: shortDate(w.date ?? ''), weightKg: w.weightKg }))}
              goals={{ steps: goals.stepGoal, sleepHours: goals.sleepGoalMinutes / 60, water: goals.waterGoal }}
              describedBy="pp-progress-table"
            />
          </Suspense>

          {/* Accessible fallback for the charts (Design.md 10) */}
          <table id="pp-progress-table" className="pp-visually-hidden">
            <caption>{t('member.progress.tableCaption')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('member.progress.date')}</th>
                <th scope="col">{t('member.progress.steps')}</th>
                <th scope="col">{t('member.progress.sleep')}</th>
                <th scope="col">{t('member.progress.water')}</th>
                <th scope="col">{t('member.progress.kcal')}</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.date}>
                  <th scope="row">{formatDay(row.date)}</th>
                  {row.logged ? (
                    <>
                      <td>{formatNumber(row.steps)}</td>
                      <td>{row.sleepHours != null ? t('member.progress.hours', { value: formatNumber(row.sleepHours) }) : dash}</td>
                      <td>{formatNumber(row.water)}</td>
                      <td>{formatNumber(row.kcal)}</td>
                    </>
                  ) : (
                    <td colSpan={4}>{t('member.progress.notLogged')}</td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </>
      )}

      <Link to="/app/me/badges" className="pp-text-link pp-pressable">
        {t('member.badges.open')}
      </Link>
    </div>
  );
};

export default ProgressPage;
