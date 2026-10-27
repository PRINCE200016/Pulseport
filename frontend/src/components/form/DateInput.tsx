import { useEffect, useMemo, useState } from 'react';
import { DatePicker, Select } from 'antd';
import dayjs from 'dayjs';
import { useTranslation } from 'react-i18next';
import { useIsPhone } from '../ui/state';

interface DateInputProps {
  id?: string;
  /** ISO date "YYYY-MM-DD", or "YYYY-MM" with picker="month". */
  value: string | null | undefined;
  onChange: (value: string | null) => void;
  onBlur?: () => void;
  picker?: 'date' | 'month';
  min?: string;
  max?: string;
  disabled?: boolean;
  invalid?: boolean;
  describedBy?: string;
  allowClear?: boolean;
  className?: string;
  /** For filters without a visible label. */
  ariaLabel?: string;
}

/**
 * A date (or month) input that works on phones: the phone's own date picker there, which never
 * runs off the screen, and the antd popup on larger screens (kept inside the viewport by CSS).
 */
export const DateInput = ({ id, value, onChange, onBlur, picker = 'date', min, max, disabled, invalid, describedBy, allowClear = true, className, ariaLabel }: DateInputProps) => {
  const phone = useIsPhone();
  const month = picker === 'month';
  if (phone) {
    return (
      <input
        id={id}
        type={month ? 'month' : 'date'}
        className={['ant-input', 'pp-native-date', invalid ? 'ant-input-status-error' : '', className].filter(Boolean).join(' ')}
        value={value ?? ''}
        min={min}
        max={max}
        disabled={disabled}
        required={!allowClear}
        aria-invalid={invalid}
        aria-describedby={describedBy}
        aria-label={ariaLabel}
        onChange={(e) => onChange(e.target.value || (allowClear ? null : value ?? null))}
        onBlur={onBlur}
      />
    );
  }
  return (
    <DatePicker
      id={id}
      picker={picker}
      className={['pp-date-input', className].filter(Boolean).join(' ')}
      popupClassName="pp-picker-popup"
      value={value ? dayjs(month ? `${value}-01` : value) : null}
      onChange={(v) => onChange(v ? v.format(month ? 'YYYY-MM' : 'YYYY-MM-DD') : null)}
      onBlur={onBlur}
      format={month ? 'MMM YYYY' : 'DD MMM YYYY'}
      inputReadOnly
      allowClear={allowClear}
      disabled={disabled}
      minDate={min ? dayjs(month ? `${min}-01` : min) : undefined}
      maxDate={max ? dayjs(month ? `${max}-01` : max) : undefined}
      status={invalid ? 'error' : undefined}
      aria-invalid={invalid}
      aria-describedby={describedBy}
      aria-label={ariaLabel}
      placeholder={ariaLabel}
    />
  );
};

const pad = (n: number) => String(n).padStart(2, '0');
const daysIn = (year: number, month: number) => new Date(year, month, 0).getDate();

/**
 * Date of birth as Day / Month / Year selects (Bug A): no calendar to scroll back through decades,
 * nothing that can run off a phone screen. Years from 10 to 100 years ago, newest first. The value
 * is "YYYY-MM-DD" once all three are chosen, else null.
 */
export const BirthDateSelects = ({
  id,
  value,
  onChange,
  invalid,
  describedBy,
  disabled,
}: {
  id?: string;
  value: string | null | undefined;
  onChange: (value: string | null) => void;
  invalid?: boolean;
  describedBy?: string;
  disabled?: boolean;
}) => {
  const { t, i18n } = useTranslation();
  // Partial choices (only a year so far) live here; the form value is set once all three are chosen
  const parse = (v: string | null | undefined) => {
    const [py, pm, pd] = (v ?? '').split('-').map((p) => (p ? Number(p) : undefined));
    return { y: py, m: pm, d: pd };
  };
  const [parts, setParts] = useState(() => parse(value));
  useEffect(() => {
    if (value) setParts(parse(value));
  }, [value]);
  const { y, m, d } = parts;
  const thisYear = new Date().getFullYear();
  const years = useMemo(() => Array.from({ length: 91 }, (_, i) => thisYear - 10 - i), [thisYear]);
  const monthNames = useMemo(
    () => Array.from({ length: 12 }, (_, i) => new Intl.DateTimeFormat(i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN', { month: 'long' }).format(new Date(2000, i, 1))),
    [i18n.resolvedLanguage],
  );
  const maxDay = y && m ? daysIn(y, m) : 31;
  const emit = (year?: number, month?: number, day?: number) => {
    const fixedDay = year && month && day ? Math.min(day, daysIn(year, month)) : day;
    setParts({ y: year, m: month, d: fixedDay });
    if (year && month && fixedDay) onChange(`${year}-${pad(month)}-${pad(fixedDay)}`);
    else if (value) onChange(null);
  };
  const common = { disabled, status: invalid ? ('error' as const) : undefined, 'aria-invalid': invalid, 'aria-describedby': describedBy };
  return (
    <div className="pp-birth-date" role="group" aria-labelledby={id ? `${id}-label` : undefined}>
      <Select
        id={id}
        {...common}
        aria-label={t('form.day')}
        placeholder={t('form.day')}
        value={d}
        onChange={(day: number) => emit(y, m, day)}
        options={Array.from({ length: maxDay }, (_, i) => ({ value: i + 1, label: String(i + 1) }))}
        popupMatchSelectWidth={false}
      />
      <Select
        {...common}
        aria-label={t('form.month')}
        placeholder={t('form.month')}
        value={m}
        onChange={(month: number) => emit(y, month, d)}
        options={monthNames.map((label, i) => ({ value: i + 1, label }))}
        popupMatchSelectWidth={false}
      />
      <Select
        {...common}
        aria-label={t('form.year')}
        placeholder={t('form.year')}
        value={y}
        onChange={(year: number) => emit(year, m, d)}
        options={years.map((year) => ({ value: year, label: String(year) }))}
        popupMatchSelectWidth={false}
      />
    </div>
  );
};
