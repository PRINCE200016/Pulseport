import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Bar, BarChart, CartesianGrid, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { formatNumber } from '../../../utils/format';
import type { ChartRow } from '../pages/ProgressPage';
import '../member.css';

// Recharts is only imported here, and this module only loads on Progress (Design.md 10)

interface ChartsProps {
  rows: ChartRow[];
  weights: { label: string; weightKg?: number }[];
  goals: { steps: number; sleepHours: number; water: number };
  describedBy: string;
}

const axis = { fontSize: 12, fill: 'var(--pp-text-tertiary)' };
const tooltipStyle = {
  contentStyle: { background: 'var(--pp-surface-raised)', border: '1px solid var(--pp-border)', borderRadius: 10, color: 'var(--pp-text)' },
  cursor: { fill: 'var(--pp-primary-soft)' },
};

type Metric = { key: keyof ChartRow; title: string; color: string; goal?: number; format: (v: number) => string };

/** Bars per day with a dashed goal line; days without a log stay empty slots (7.2 ProgressChart). */
export const ProgressCharts = ({ rows, weights, goals, describedBy }: ChartsProps) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const metrics: Metric[] = [
    { key: 'steps', title: t('member.progress.steps'), color: 'var(--pp-pulse)', goal: goals.steps, format: (v) => formatNumber(v) },
    { key: 'sleepHours', title: t('member.progress.sleep'), color: 'var(--pp-sleep)', goal: goals.sleepHours, format: (v) => t('member.progress.hours', { value: formatNumber(v, { maximumFractionDigits: 1 }) }) },
    { key: 'water', title: t('member.progress.water'), color: 'var(--pp-water)', goal: goals.water, format: (v) => formatNumber(v) },
    { key: 'kcal', title: t('member.progress.kcal'), color: 'var(--pp-turmeric)', format: (v) => formatNumber(v) },
  ];

  return (
    <div className="pp-charts">
      {metrics.map((metric) => (
        <figure key={metric.key} className="pp-chart" aria-describedby={describedBy}>
          <figcaption className="pp-chart__title">{metric.title}</figcaption>
          <ResponsiveContainer width="100%" height={200}>
            <BarChart data={rows} margin={{ top: 8, right: 4, bottom: 0, left: 0 }}>
              <CartesianGrid vertical={false} stroke="var(--pp-border)" />
              <XAxis dataKey="label" tick={axis} tickLine={false} axisLine={false} interval="preserveStartEnd" minTickGap={8} />
              <YAxis tick={axis} tickLine={false} axisLine={false} width={44} tickFormatter={(v: number) => formatNumber(v, { notation: 'compact' })} />
              <Tooltip {...tooltipStyle} formatter={(v: number) => [metric.format(v), metric.title]} />
              {metric.goal ? <ReferenceLine y={metric.goal} stroke="var(--pp-border-strong)" strokeDasharray="4 4" ifOverflow="extendDomain" /> : null}
              <Bar
                dataKey={metric.key}
                fill={metric.color}
                radius={[4, 4, 0, 0]}
                maxBarSize={24}
                isAnimationActive={false}
                cursor="pointer"
                onClick={(row: ChartRow) => navigate(`/app/log?date=${row.date}`)}
              />
            </BarChart>
          </ResponsiveContainer>
        </figure>
      ))}
      {weights.length > 0 && (
        <figure className="pp-chart" aria-describedby={describedBy}>
          <figcaption className="pp-chart__title">{t('member.progress.weight')}</figcaption>
          <ResponsiveContainer width="100%" height={200}>
            <LineChart data={weights} margin={{ top: 8, right: 8, bottom: 0, left: 0 }}>
              <CartesianGrid vertical={false} stroke="var(--pp-border)" />
              <XAxis dataKey="label" tick={axis} tickLine={false} axisLine={false} interval="preserveStartEnd" minTickGap={8} />
              <YAxis tick={axis} tickLine={false} axisLine={false} width={44} domain={['dataMin - 1', 'dataMax + 1']} />
              <Tooltip {...tooltipStyle} formatter={(v: number) => [t('member.progress.kg', { value: formatNumber(v, { maximumFractionDigits: 1 }) }), t('member.progress.weight')]} />
              <Line type="monotone" dataKey="weightKg" stroke="var(--pp-primary)" strokeWidth={2} dot={{ r: 3 }} isAnimationActive={false} />
            </LineChart>
          </ResponsiveContainer>
        </figure>
      )}
    </div>
  );
};

export default ProgressCharts;
