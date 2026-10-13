import i18n from '../i18n/i18n';

// Numbers and dates always go through Intl with en-IN / hi-IN (Design.md 1.5, 4.1).
// Non-breaking space between a number and its unit: "8,000 steps", "₹1,500".
export const NBSP = ' ';

const locale = () => (i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN');

/** Parses "YYYY-MM-DD" as a local calendar date (no UTC shift); other strings as instants. */
export const toDate = (value: string | Date): Date => {
  if (value instanceof Date) return value;
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  return match ? new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3])) : new Date(value);
};

export const formatNumber = (value: number | null | undefined, options?: Intl.NumberFormatOptions) =>
  value == null ? '-' : new Intl.NumberFormat(locale(), options).format(value);

/** Indian grouping, whole rupees unless the amount has paise. */
export const formatCurrency = (value: number | string | null | undefined) => {
  if (value == null || value === '') return '-';
  const amount = Number(value);
  return new Intl.NumberFormat(locale(), {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: Number.isInteger(amount) ? 0 : 2,
  }).format(amount);
};

/**
 * Chart axes in Indian units: "₹5K", "₹1.5L", "₹2Cr"; Hindi uses Intl ("₹5 हज़ार", "₹1.5 लाख"). English is
 * formatted here because Chromium's en-IN compact form writes thousands as "T", which reads as trillion.
 */
export const formatCompactCurrency = (value: number) => {
  if (locale() === 'hi-IN')
    return new Intl.NumberFormat('hi-IN', { style: 'currency', currency: 'INR', notation: 'compact', minimumFractionDigits: 0, maximumFractionDigits: 1 }).format(value);
  const short = (n: number, unit: string) => `₹${new Intl.NumberFormat('en-IN', { maximumFractionDigits: 1 }).format(n)}${unit}`;
  const abs = Math.abs(value);
  if (abs >= 1e7) return short(value / 1e7, 'Cr');
  if (abs >= 1e5) return short(value / 1e5, 'L');
  if (abs >= 1e3) return short(value / 1e3, 'K');
  return short(value, '');
};

/** UI date: "Fri, 9 Oct" (adds the year when it is not this year). */
export const formatDay = (value: string | Date | null | undefined) => {
  if (!value) return '-';
  const date = toDate(value);
  const sameYear = date.getFullYear() === new Date().getFullYear();
  return new Intl.DateTimeFormat(locale(), {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
    ...(sameYear ? {} : { year: 'numeric' }),
  }).format(date);
};

/** Month from "YYYY-MM" (or a date in it): "Oct 2026"; short: "Oct". */
export const formatMonth = (value: string | null | undefined, short = false) => {
  if (!value) return '-';
  const [y, m] = value.split('-').map(Number) as [number, number];
  return new Intl.DateTimeFormat(locale(), short ? { month: 'short' } : { month: 'short', year: 'numeric' }).format(new Date(y, m - 1, 1));
};

/** Table date: "09 Oct 2026". */
export const formatDate = (value: string | Date | null | undefined) =>
  value ? new Intl.DateTimeFormat(locale(), { day: '2-digit', month: 'short', year: 'numeric' }).format(toDate(value)) : '-';

export const formatDateTime = (value: string | Date | null | undefined) =>
  value
    ? new Intl.DateTimeFormat(locale(), { day: '2-digit', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit' }).format(
        toDate(value),
      )
    : '-';

/** Activity feeds only: "2 days ago". */
export const formatRelative = (value: string | Date | null | undefined, now = new Date()) => {
  if (!value) return '-';
  const seconds = Math.round((toDate(value).getTime() - now.getTime()) / 1000);
  const rtf = new Intl.RelativeTimeFormat(locale(), { numeric: 'auto' });
  const abs = Math.abs(seconds);
  if (abs < 60) return rtf.format(seconds, 'second');
  if (abs < 3600) return rtf.format(Math.round(seconds / 60), 'minute');
  if (abs < 86400) return rtf.format(Math.round(seconds / 3600), 'hour');
  if (abs < 86400 * 30) return rtf.format(Math.round(seconds / 86400), 'day');
  return formatDate(value);
};

/** Minutes as "7 h 20 m". */
export const formatMinutes = (minutes: number | null | undefined) => {
  if (minutes == null) return '-';
  const h = Math.floor(minutes / 60);
  const m = Math.round(minutes % 60);
  return h ? `${h}${NBSP}h ${m}${NBSP}m` : `${m}${NBSP}m`;
};

/** Today's local calendar date as "YYYY-MM-DD". */
export const isoToday = (now = new Date()) =>
  `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
