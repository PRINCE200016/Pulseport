import { useId, useState } from 'react';
import { Button } from 'antd';
import { MinusOutlined, PlusOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import i18n from '../../../i18n/i18n';
import { formatDay, formatMinutes, formatNumber, isoToday, toDate } from '../../../utils/format';
import '../member.css';

const MAX_STEPS = 100000;
const MAX_WATER = 30;

// ---------- Sleep: pure helpers ----------

const toMinutes = (time: string) => {
  const match = /^(\d{1,2}):(\d{2})/.exec(time);
  return match ? Number(match[1]) * 60 + Number(match[2]) : null;
};

/** Minutes between two clock times, crossing midnight when wake-up is earlier than bedtime. */
export const sleepDuration = (sleptAt: string, wokeAt: string): number | null => {
  const start = toMinutes(sleptAt);
  const end = toMinutes(wokeAt);
  if (start === null || end === null || start === end) return null;
  return (end - start + 1440) % 1440;
};

const pad = (n: number) => String(n).padStart(2, '0');

const shiftDay = (iso: string, days: number) => {
  const d = toDate(iso);
  d.setDate(d.getDate() + days);
  return isoToday(d);
};

// shortcut: uses the device's timezone offset, assumed to be the gym's (Asia/Kolkata); send the
// gym timezone from /me/home if members travel.
const withOffset = (day: string, time: string) => {
  const [h, m] = time.split(':').map(Number);
  const date = toDate(day);
  date.setHours(h!, m!);
  const offset = -date.getTimezoneOffset();
  const sign = offset >= 0 ? '+' : '-';
  return `${day}T${pad(h!)}:${pad(m!)}:00${sign}${pad(Math.floor(Math.abs(offset) / 60))}:${pad(Math.abs(offset) % 60)}`;
};

/**
 * The night that ends on the log day: a bedtime later than the wake-up time was the evening before
 * (23:00 to 06:30), otherwise both times are on the log day (00:30 to 07:00).
 */
export const sleepRange = (logDate: string, sleptAt: string, wokeAt: string) => {
  const start = toMinutes(sleptAt)!;
  const end = toMinutes(wokeAt)!;
  return { sleepStart: withOffset(start > end ? shiftDay(logDate, -1) : logDate, sleptAt), sleepEnd: withOffset(logDate, wokeAt) };
};

/** An API instant as the local "HH:MM" a time input shows. */
export const toClock = (iso?: string | null) => {
  if (!iso) return '';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? '' : `${pad(d.getHours())}:${pad(d.getMinutes())}`;
};

/** Today and the six days before it, newest last (D18 edit window). */
export const editableDays = (today = isoToday()) => Array.from({ length: 7 }, (_, i) => shiftDay(today, i - 6));

// ---------- Components ----------

/** A glass outline whose water rises from the bottom (transform only, 150 ms). */
export const GlassIcon = ({ filled }: { filled: boolean }) => (
  <svg className={`pp-glass${filled ? ' pp-glass--filled' : ''}`} viewBox="0 0 24 28" width="1em" height="1.15em" aria-hidden="true" focusable="false">
    <rect className="pp-glass__water" x="6" y="10" width="12" height="15" rx="1" />
    <path d="M4 3 H20 L18 25.5 a1.5 1.5 0 0 1 -1.5 1.5 H7.5 A1.5 1.5 0 0 1 6 25.5 Z" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round" />
  </svg>
);

interface QuickStepperProps {
  id?: string;
  value: number | null;
  onChange: (value: number | null) => void;
  disabled?: boolean;
}

/** Big numeric steps input with +500 / +1000 pills (Design.md 7.2). */
export const QuickStepper = ({ id, value, onChange, disabled }: QuickStepperProps) => {
  const { t } = useTranslation();
  const fallbackId = useId();
  const inputId = id ?? fallbackId;
  const add = (n: number) => onChange(Math.min((value ?? 0) + n, MAX_STEPS));
  return (
    <div className="pp-quick-stepper">
      <label className="pp-field__label" htmlFor={inputId}>
        {t('member.log.steps')}
      </label>
      <input
        id={inputId}
        className="pp-quick-stepper__input pp-stat"
        inputMode="numeric"
        autoComplete="off"
        placeholder="0"
        disabled={disabled}
        aria-describedby={`${inputId}-hint`}
        value={value === null ? '' : String(value)}
        onChange={(e) => {
          const digits = e.target.value.replace(/\D/g, '');
          onChange(digits ? Math.min(Number(digits), MAX_STEPS) : null);
        }}
      />
      <span id={`${inputId}-hint`} className="pp-field__hint">
        {t('member.log.stepsHint')}
      </span>
      <div className="pp-pill-row">
        {[500, 1000].map((n) => (
          <button key={n} type="button" className="pp-pill pp-pressable" disabled={disabled} onClick={() => add(n)}>
            +{formatNumber(n)}
          </button>
        ))}
      </div>
    </div>
  );
};

interface SleepPickerProps {
  sleptAt: string;
  wokeAt: string;
  onChange: (next: { sleptAt: string; wokeAt: string }) => void;
  disabled?: boolean;
}

/** Bedtime and wake-up time with the duration shown live; handles crossing midnight (7.2). */
export const SleepPicker = ({ sleptAt, wokeAt, onChange, disabled }: SleepPickerProps) => {
  const { t } = useTranslation();
  const id = useId();
  const minutes = sleepDuration(sleptAt, wokeAt);
  return (
    <div className="pp-sleep-picker">
      <div className="pp-sleep-picker__fields">
        <div className="pp-field">
          <label className="pp-field__label" htmlFor={`${id}-start`}>
            {t('member.log.sleptAt')}
          </label>
          <input
            id={`${id}-start`}
            type="time"
            className="pp-time-input"
            value={sleptAt}
            disabled={disabled}
            onChange={(e) => onChange({ sleptAt: e.target.value, wokeAt })}
          />
        </div>
        <div className="pp-field">
          <label className="pp-field__label" htmlFor={`${id}-end`}>
            {t('member.log.wokeAt')}
          </label>
          <input
            id={`${id}-end`}
            type="time"
            className="pp-time-input"
            value={wokeAt}
            disabled={disabled}
            onChange={(e) => onChange({ sleptAt, wokeAt: e.target.value })}
          />
        </div>
      </div>
      <p className="pp-sleep-picker__duration" aria-live="polite">
        {minutes === null ? (
          t('member.log.sleepEmpty')
        ) : (
          <>
            <span className="pp-stat">{formatMinutes(minutes)}</span> {t('member.log.sleepUnit')}
          </>
        )}
      </p>
    </div>
  );
};

interface WaterCounterProps {
  value: number;
  goal: number;
  onChange: (value: number) => void;
  disabled?: boolean;
}

/** Glasses of water: tap a glass to fill up to it, − / + pills, number in stat-lg (7.2). */
export const WaterCounter = ({ value, goal, onChange, disabled }: WaterCounterProps) => {
  const { t } = useTranslation();
  const glasses = Math.min(Math.max(goal, value, 1), MAX_WATER);
  return (
    <div className="pp-water">
      <div className="pp-water__head">
        <button
          type="button"
          className="pp-pill pp-pill--round pp-pressable"
          aria-label={t('member.log.waterLess')}
          disabled={disabled || value <= 0}
          onClick={() => onChange(value - 1)}
        >
          <MinusOutlined aria-hidden="true" />
        </button>
        <p className="pp-water__count" aria-live="polite">
          <span className="pp-stat pp-water__number">{formatNumber(value)}</span>{' '}
          <span className="pp-water__goal">{t('member.log.waterOf', { goal: formatNumber(goal) })}</span>
        </p>
        <button
          type="button"
          className="pp-pill pp-pill--round pp-pressable"
          aria-label={t('member.log.waterMore')}
          disabled={disabled || value >= MAX_WATER}
          onClick={() => onChange(value + 1)}
        >
          <PlusOutlined aria-hidden="true" />
        </button>
      </div>
      <div className="pp-water__glasses">
        {Array.from({ length: glasses }, (_, i) => (
          <button
            key={i}
            type="button"
            className="pp-water__glass pp-pressable"
            disabled={disabled}
            aria-pressed={i < value}
            aria-label={t('member.log.waterSet', { count: i + 1 })}
            // tapping the last filled glass empties it
            onClick={() => onChange(i + 1 === value ? i : i + 1)}
          >
            <GlassIcon filled={i < value} />
          </button>
        ))}
      </div>
    </div>
  );
};

interface WeightInputProps {
  last?: { date?: string; weightKg?: number };
  saving?: boolean;
  disabled?: boolean;
  error?: string;
  onSave: (weightKg: number) => void;
}

/** kg with one decimal; shows the last value and its date (7.2). */
export const WeightInput = ({ last, saving, disabled, error, onSave }: WeightInputProps) => {
  const { t } = useTranslation();
  const id = useId();
  const [text, setText] = useState('');
  const value = Number(text.replace(',', '.'));
  const valid = text !== '' && Number.isFinite(value) && value >= 20 && value <= 300;
  return (
    <div className="pp-weight">
      {last?.weightKg != null && (
        <p className="pp-muted pp-weight__last">
          {t('member.log.weightLast', { value: formatNumber(last.weightKg, { maximumFractionDigits: 1 }), date: formatDay(last.date) })}
        </p>
      )}
      <div className="pp-field">
        <label className="pp-field__label" htmlFor={id}>
          {t('member.log.weightLabel')}
        </label>
        <div className="pp-weight__row">
          <input
            id={id}
            className="pp-weight__input pp-stat"
            inputMode="decimal"
            autoComplete="off"
            placeholder={last?.weightKg != null ? String(last.weightKg) : '70.0'}
            value={text}
            disabled={disabled}
            aria-invalid={!!error}
            aria-describedby={`${id}-msg`}
            onChange={(e) => setText(e.target.value.replace(/[^\d.,]/g, '').slice(0, 5))}
          />
          <span className="pp-weight__unit">{t('member.log.kg')}</span>
          <Button size="large" loading={saving} disabled={disabled || !valid} onClick={() => onSave(Math.round(value * 10) / 10)}>
            {t('member.log.saveWeight')}
          </Button>
        </div>
        <span id={`${id}-msg`} className={error ? 'pp-field__error' : 'pp-field__hint'} role={error ? 'alert' : undefined}>
          {error ?? t('member.log.weightHint')}
        </span>
      </div>
    </div>
  );
};

/** Which day to log: today and the six before it as pills (7.2). */
export const DatePills = ({ value, onChange, today = isoToday() }: { value: string; onChange: (date: string) => void; today?: string }) => {
  const { t } = useTranslation();
  const locale = i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN';
  const weekday = new Intl.DateTimeFormat(locale, { weekday: 'short' });
  return (
    <div className="pp-date-pills" role="group" aria-label={t('member.log.chooseDay')}>
      {editableDays(today).map((day) => {
        const date = toDate(day);
        return (
          <button
            key={day}
            type="button"
            className="pp-date-pill pp-pressable"
            aria-pressed={day === value}
            aria-label={day === today ? t('member.log.today') : formatDay(day)}
            onClick={() => onChange(day)}
          >
            <span className="pp-date-pill__weekday">{day === today ? t('member.log.today') : weekday.format(date)}</span>
            <span className="pp-date-pill__day pp-stat">{formatNumber(date.getDate())}</span>
          </button>
        );
      })}
    </div>
  );
};
