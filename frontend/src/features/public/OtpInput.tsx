import { useId, useRef, type ClipboardEvent, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import './public-screens.css';

const LENGTH = 6;

interface OtpInputProps {
  value: string;
  onChange: (value: string) => void;
  label: string;
  error?: string;
  inputRef?: (el: HTMLInputElement | null) => void;
}

/**
 * Six boxes for the reset code (Design.md 8.1): auto-advance, Backspace goes back, and a paste or
 * an SMS/email autofill of the whole code fills every box.
 */
export const OtpInput = ({ value, onChange, label, error, inputRef }: OtpInputProps) => {
  const { t } = useTranslation();
  const id = useId();
  const boxes = useRef<(HTMLInputElement | null)[]>([]);
  const digits = Array.from({ length: LENGTH }, (_, i) => (value[i] ?? '').trim());
  // Empty boxes are kept as spaces so a gap in the middle never shifts later digits
  const emit = (next: string[]) => onChange(next.map((d) => d || ' ').join('').trimEnd());

  const fill = (from: number, text: string) => {
    const incoming = text.replace(/\D/g, '');
    if (!incoming) return;
    const next = [...digits];
    incoming
      .slice(0, LENGTH - from)
      .split('')
      .forEach((d, i) => {
        next[from + i] = d;
      });
    emit(next);
    boxes.current[Math.min(from + incoming.length, LENGTH - 1)]?.focus();
  };

  const onKeyDown = (index: number, event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'Backspace' && !digits[index] && index > 0) {
      event.preventDefault();
      const next = [...digits];
      next[index - 1] = '';
      emit(next);
      boxes.current[index - 1]?.focus();
    } else if (event.key === 'ArrowLeft' && index > 0) boxes.current[index - 1]?.focus();
    else if (event.key === 'ArrowRight' && index < LENGTH - 1) boxes.current[index + 1]?.focus();
  };

  const onPaste = (index: number, event: ClipboardEvent<HTMLInputElement>) => {
    event.preventDefault();
    fill(index, event.clipboardData.getData('text'));
  };

  return (
    <div className="pp-field">
      <span className="pp-field__label" id={`${id}-label`}>
        {label}
      </span>
      <div className="pp-otp" role="group" aria-labelledby={`${id}-label`} aria-describedby={error ? `${id}-error` : undefined}>
        {digits.map((digit, index) => (
          <input
            key={index}
            ref={(el) => {
              boxes.current[index] = el;
              if (index === 0) inputRef?.(el);
            }}
            className={`pp-otp__box${error ? ' pp-otp__box--error' : ''}`}
            value={digit}
            inputMode="numeric"
            autoComplete={index === 0 ? 'one-time-code' : 'off'}
            aria-label={t('public.forgot.digit', { n: index + 1 })}
            aria-invalid={!!error}
            onFocus={(e) => e.target.select()}
            onKeyDown={(e) => onKeyDown(index, e)}
            onPaste={(e) => onPaste(index, e)}
            onChange={(e) => {
              const text = e.target.value;
              if (!text) {
                const next = [...digits];
                next[index] = '';
                emit(next);
              } else {
                // A single typed digit replaces the box; an autofill delivers the whole code at once
                fill(index, text.length > 1 && digit ? text.replace(digit, '') || text : text);
              }
            }}
          />
        ))}
      </div>
      {error && (
        <span id={`${id}-error`} className="pp-field__error" role="alert">
          {error}
        </span>
      )}
    </div>
  );
};
