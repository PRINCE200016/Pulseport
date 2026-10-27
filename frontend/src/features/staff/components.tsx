import { useId } from 'react';
import { Link } from 'react-router-dom';
import { App, Button, Select } from 'antd';
import { PhoneOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { Bar, BarChart, CartesianGrid, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDate, formatDay, formatNumber, toDate } from '../../utils/format';
import { useOwnerBranches, useStaff, type MemberRenewalDue } from './api';
import './staff.css';

/**
 * Owner branch scope (Design.md 6.4): a URL filter (?branchId=), not a security boundary. Renders
 * nothing for Branch Admins, who never see a branch selector.
 */
export const BranchScope = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const { values, set } = useUrlState(['branchId'] as const);
  const branches = useOwnerBranches(isOwner);
  const id = useId();
  if (!isOwner) return null;
  return (
    <div className="pp-branch-scope">
      <label htmlFor={id} className="pp-visually-hidden">
        {t('staff.scope.label')}
      </label>
      <Select
        id={id}
        className="pp-branch-scope__select"
        value={values.branchId}
        loading={branches.isLoading}
        onChange={(value: string) => set({ branchId: value || null })}
        options={[
          { value: '', label: t('staff.scope.all') },
          ...(branches.data?.items ?? []).map((b) => ({
            value: String(b.id),
            label: b.status === 'INACTIVE' ? t('staff.scope.inactive', { name: b.name }) : b.name,
          })),
        ]}
        popupMatchSelectWidth={false}
      />
    </div>
  );
};

type Tone = 'success' | 'warning' | 'danger' | 'info' | 'muted' | 'neutral';

const ToneTag = ({ tone, children }: { tone: Tone; children: string }) => (
  <span className={`pp-status-tag pp-status-tag--${tone === 'neutral' ? 'muted' : tone} pp-staff-tag--${tone}`}>
    {tone !== 'neutral' && <span className="pp-status-tag__dot" aria-hidden="true" />}
    {children}
  </span>
);

/** Coverage today: Active / Expiring / Expired (Design.md 8.4 Members). */
export const MembershipTag = ({ state }: { state?: string }) => {
  const { t } = useTranslation();
  if (!state) return null;
  const tone: Tone = state === 'ACTIVE' ? 'success' : state === 'EXPIRING' ? 'warning' : 'muted';
  return <ToneTag tone={tone}>{t(`staff.coverage.${state}`)}</ToneTag>;
};

/** RenewalRow days-left tone (Design.md 8.4): 0-1 danger-soft, 2-3 warning-soft, 4+ neutral. */
export const daysLeftTone = (days: number): Tone => (days <= 1 ? 'danger' : days <= 3 ? 'warning' : 'neutral');

export const DaysLeftTag = ({ days }: { days: number }) => {
  const { t } = useTranslation();
  return <ToneTag tone={daysLeftTone(days)}>{days === 0 ? t('staff.days.today') : t('staff.days.left', { count: days })}</ToneTag>;
};

/** Tap to call from the front desk (Design.md 6.5). */
export const PhoneLink = ({ phone, name, icon }: { phone?: string; name?: string; icon?: boolean }) => {
  const { t } = useTranslation();
  if (!phone) return null;
  return icon ? (
    <a href={`tel:${phone}`} className="pp-icon-btn pp-pressable" aria-label={t('staff.call', { name })}>
      <PhoneOutlined aria-hidden="true" />
    </a>
  ) : (
    <a href={`tel:${phone}`} className="pp-tel">
      {phone}
    </a>
  );
};

/** Renewals list item (Design.md 7.3 RenewalRow). */
export const RenewalRow = ({
  row,
  onRenew,
  onRenewSame,
  showBranch,
}: {
  row: MemberRenewalDue;
  onRenew: (row: MemberRenewalDue) => void;
  /** One-tap renewal on the member's current plan (#9). */
  onRenewSame: (row: MemberRenewalDue) => void;
  showBranch: boolean;
}) => {
  const { t } = useTranslation();
  const { base } = useStaff();
  return (
    <article className="pp-surface pp-staff-card" aria-label={row.fullName}>
      <div className="pp-staff-card__top">
        <Link className="pp-staff-card__title" to={`${base}/members/${row.memberId}`} title={row.fullName}>
          {row.fullName}
        </Link>
        <DaysLeftTag days={row.daysLeft ?? 0} />
      </div>
      <p className="pp-staff-card__meta">
        {[row.memberCode, row.planName, showBranch ? row.branchName : null].filter(Boolean).join(' · ')}
      </p>
      <p className="pp-staff-card__meta">{t('staff.renewals.ends', { date: formatDay(row.endDate) })}</p>
      <div className="pp-staff-card__actions">
        <PhoneLink phone={row.phone} />
        <Button onClick={() => onRenew(row)} aria-label={t('staff.renewals.otherPlanFor', { name: row.fullName })}>
          {t('staff.renewSame.otherPlan')}
        </Button>
        <Button type="primary" onClick={() => onRenewSame(row)} aria-label={t('staff.renewals.renewSameFor', { name: row.fullName })}>
          {t('staff.renewals.renewSame')}
        </Button>
      </div>
    </article>
  );
};

/** PLAN_LIMIT_REACHED as a modal with the role's next step (Design.md 9). */
export const usePlanLimitModal = () => {
  const { modal } = App.useApp();
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  return (message?: string) =>
    modal.warning({
      title: t('staff.limit.title'),
      content: `${message ?? ''} ${isOwner ? t('staff.limit.owner') : t('staff.limit.branch')}`.trim(),
      okText: t('common.close'),
    });
};

interface ChartPoint {
  date?: string;
  value?: number | null;
}

/**
 * 200 px chart with a text summary and a visually hidden table (Design.md 6.5, 10). Series colours
 * come from CSS variables so light and dark mode follow the tokens.
 */
export const TrendChart = ({
  data,
  colorVar,
  label,
  summary,
  kind = 'bar',
  unit,
  formatTick = (iso: string) => String(toDate(iso).getDate()),
  formatPoint = (iso: string) => formatDay(iso),
  formatRow = (iso: string) => formatDate(iso),
  formatValue = (value: number) => `${formatNumber(value)}${unit ? ` ${unit}` : ''}`,
  formatAxis,
}: {
  data: ChartPoint[];
  colorVar: string;
  label: string;
  summary: string;
  kind?: 'bar' | 'line';
  unit?: string;
  /** Axis tick, tooltip title and table row header for a point's date; the defaults show days. */
  formatTick?: (date: string) => string;
  formatPoint?: (date: string) => string;
  formatRow?: (date: string) => string;
  formatValue?: (value: number) => string;
  /** Short y-axis labels for large values (e.g. "₹1.5L"); the axis widens to fit them. */
  formatAxis?: (value: number) => string;
}) => {
  const id = useId();
  const tooltip = (
    <Tooltip
      cursor={{ fill: 'var(--pp-primary-soft)' }}
      labelFormatter={(iso: string) => formatPoint(iso)}
      formatter={(value: number) => [formatValue(value), label]}
      contentStyle={{ background: 'var(--pp-surface-raised)', border: '1px solid var(--pp-border)', borderRadius: 10 }}
    />
  );
  const axes = (
    <>
      <CartesianGrid vertical={false} stroke="var(--pp-border)" />
      <XAxis dataKey="date" tickFormatter={formatTick} tick={{ fill: 'var(--pp-text-tertiary)', fontSize: 12 }} tickLine={false} axisLine={false} />
      <YAxis
        width={formatAxis ? 64 : 40}
        tickFormatter={formatAxis}
        tick={{ fill: 'var(--pp-text-tertiary)', fontSize: 12 }}
        tickLine={false}
        axisLine={false}
        allowDecimals={false}
      />
    </>
  );
  return (
    <figure className="pp-chart" aria-describedby={`${id}-summary`}>
      <div className="pp-chart__plot" aria-hidden="true">
        <ResponsiveContainer width="100%" height="100%">
          {kind === 'bar' ? (
            <BarChart data={data} margin={{ top: 8, right: 0, left: -8, bottom: 0 }}>
              {axes}
              {tooltip}
              <Bar dataKey="value" fill={`var(${colorVar})`} radius={[4, 4, 0, 0]} isAnimationActive={false} />
            </BarChart>
          ) : (
            <LineChart data={data} margin={{ top: 8, right: 8, left: -8, bottom: 0 }}>
              {axes}
              {tooltip}
              <Line dataKey="value" stroke={`var(${colorVar})`} strokeWidth={2} dot={{ r: 3 }} isAnimationActive={false} connectNulls />
            </LineChart>
          )}
        </ResponsiveContainer>
      </div>
      <figcaption id={`${id}-summary`} className="pp-chart__summary">
        {summary}
      </figcaption>
      <table className="pp-visually-hidden">
        <caption>{label}</caption>
        <tbody>
          {data.map((p) => (
            <tr key={p.date}>
              <th scope="row">{p.date ? formatRow(p.date) : '-'}</th>
              <td>{p.value == null ? '-' : formatValue(p.value)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  );
};
