import { useId, type ReactNode } from 'react';
import {
  Controller,
  type Control,
  type FieldPath,
  type FieldValues,
  type UseFormSetError,
} from 'react-hook-form';
import { Checkbox, Input, InputNumber, Segmented, Select } from 'antd';
import { BirthDateSelects, DateInput } from './DateInput';
import i18n from '../../i18n/i18n';
import { toApiError, type ApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import '../ui/ui.css';

/**
 * Maps a failed request onto the form (Design.md 9): VALIDATION_ERROR / DUPLICATE field errors go
 * to their fields (nested paths like owner.email); the first errored field gets focus. Anything else
 * becomes a toast unless the caller handles it. Returns the ApiError for screen-specific handling.
 */
export const applyServerErrors = <T extends FieldValues>(
  error: unknown,
  setError: UseFormSetError<T>,
  options: { fieldMap?: Record<string, FieldPath<T>>; toastOther?: boolean } = {},
): ApiError => {
  const apiError = toApiError(error);
  const fields = apiError.fieldErrors.filter((f) => f.field);
  if (fields.length) {
    fields.forEach((f, index) => {
      const name = (options.fieldMap?.[f.field] ?? f.field) as FieldPath<T>;
      setError(name, { type: 'server', message: f.message }, { shouldFocus: index === 0 });
    });
  } else if (options.toastOther !== false && !['OFFLINE'].includes(apiError.code)) {
    toast.error(apiError.message ?? i18n.t('errors.generic'));
  }
  return apiError;
};

interface FieldShellProps {
  label: string;
  hint?: string;
  error?: string;
  required?: boolean;
  children: (ids: { inputId: string; describedBy?: string; invalid: boolean }) => ReactNode;
}

/** Label above, hint and error below, linked via aria-describedby (Design.md 10). */
export const FieldShell = ({ label, hint, error, required, children }: FieldShellProps) => {
  const id = useId();
  const hintId = hint ? `${id}-hint` : undefined;
  const errorId = error ? `${id}-error` : undefined;
  return (
    <div className="pp-field">
      <label className="pp-field__label" htmlFor={id}>
        {label}
        {required === false && <span className="pp-field__optional"> {i18n.t('form.optional')}</span>}
      </label>
      {children({ inputId: id, describedBy: [hintId, errorId].filter(Boolean).join(' ') || undefined, invalid: !!error })}
      {hint && !error && (
        <span id={hintId} className="pp-field__hint">
          {hint}
        </span>
      )}
      {error && (
        <span id={errorId} className="pp-field__error" role="alert">
          {error}
        </span>
      )}
    </div>
  );
};

interface BaseFieldProps<T extends FieldValues> {
  control: Control<T>;
  name: FieldPath<T>;
  label: string;
  hint?: string;
  /** false shows "(optional)"; forms that are all required say so once at the top. */
  required?: boolean;
  disabled?: boolean;
}

type InputExtras = Pick<
  React.InputHTMLAttributes<HTMLInputElement>,
  'type' | 'inputMode' | 'autoComplete' | 'placeholder' | 'maxLength' | 'spellCheck' | 'autoFocus'
> & { prefix?: ReactNode; addonBefore?: ReactNode };

export const TextField = <T extends FieldValues>({ control, name, label, hint, required, disabled, ...input }: BaseFieldProps<T> & InputExtras) => (
  <Controller
    control={control}
    name={name}
    render={({ field, fieldState }) => (
      <FieldShell label={label} hint={hint} error={fieldState.error?.message} required={required}>
        {({ inputId, describedBy, invalid }) => (
          <Input
            {...field}
            {...input}
            value={field.value ?? ''}
            id={inputId}
            disabled={disabled}
            status={invalid ? 'error' : undefined}
            aria-invalid={invalid}
            aria-describedby={describedBy}
          />
        )}
      </FieldShell>
    )}
  />
);

export const PasswordField = <T extends FieldValues>({
  control,
  name,
  label,
  hint,
  autoComplete = 'new-password',
}: BaseFieldProps<T> & { autoComplete?: string }) => (
  <Controller
    control={control}
    name={name}
    render={({ field, fieldState }) => (
      <FieldShell label={label} hint={hint} error={fieldState.error?.message}>
        {({ inputId, describedBy, invalid }) => (
          <Input.Password
            {...field}
            value={field.value ?? ''}
            id={inputId}
            autoComplete={autoComplete}
            status={invalid ? 'error' : undefined}
            aria-invalid={invalid}
            aria-describedby={describedBy}
            iconRender={(visible) => <span className="pp-password-toggle">{visible ? i18n.t('form.hide') : i18n.t('form.show')}</span>}
          />
        )}
      </FieldShell>
    )}
  />
);

export const TextAreaField = <T extends FieldValues>({ control, name, label, hint, required, maxLength }: BaseFieldProps<T> & { maxLength?: number }) => (
  <Controller
    control={control}
    name={name}
    render={({ field, fieldState }) => (
      <FieldShell label={label} hint={hint} error={fieldState.error?.message} required={required}>
        {({ inputId, describedBy, invalid }) => (
          <Input.TextArea
            {...field}
            value={field.value ?? ''}
            id={inputId}
            maxLength={maxLength}
            showCount={!!maxLength}
            autoSize={{ minRows: 3, maxRows: 8 }}
            status={invalid ? 'error' : undefined}
            aria-invalid={invalid}
            aria-describedby={describedBy}
          />
        )}
      </FieldShell>
    )}
  />
);

export const NumberField = <T extends FieldValues>({
  control,
  name,
  label,
  hint,
  required,
  disabled,
  min,
  max,
  step,
  decimal,
  prefix,
  suffix,
}: BaseFieldProps<T> & { min?: number; max?: number; step?: number; decimal?: boolean; prefix?: ReactNode; suffix?: ReactNode }) => (
  <Controller
    control={control}
    name={name}
    render={({ field, fieldState }) => (
      <FieldShell label={label} hint={hint} error={fieldState.error?.message} required={required}>
        {({ inputId, describedBy, invalid }) => (
          <InputNumber
            {...field}
            id={inputId}
            className="pp-number-input"
            min={min}
            max={max}
            step={step}
            prefix={prefix}
            suffix={suffix}
            disabled={disabled}
            inputMode={decimal ? 'decimal' : 'numeric'}
            status={invalid ? 'error' : undefined}
            aria-invalid={invalid}
            aria-describedby={describedBy}
          />
        )}
      </FieldShell>
    )}
  />
);

export const SelectField = <T extends FieldValues>({
  control,
  name,
  label,
  hint,
  required,
  disabled,
  options,
  placeholder,
  showSearch,
  loading,
  allowClear,
}: BaseFieldProps<T> & { options: { value: string | number; label: ReactNode }[]; placeholder?: string; showSearch?: boolean; loading?: boolean; allowClear?: boolean }) => (
  <Controller
    control={control}
    name={name}
    render={({ field, fieldState }) => (
      <FieldShell label={label} hint={hint} error={fieldState.error?.message} required={required}>
        {({ inputId, describedBy, invalid }) => (
          <Select
            {...field}
            id={inputId}
            options={options}
            placeholder={placeholder}
            disabled={disabled}
            loading={loading}
            showSearch={showSearch}
            allowClear={allowClear}
            optionFilterProp="label"
            status={invalid ? 'error' : undefined}
            aria-invalid={invalid}
            aria-describedby={describedBy}
          />
        )}
      </FieldShell>
    )}
  />
);

export const SegmentedField = <T extends FieldValues>({
  control,
  name,
  label,
  hint,
  required,
  options,
}: BaseFieldProps<T> & { options: { value: string; label: ReactNode }[] }) => (
  <Controller
    control={control}
    name={name}
    render={({ field, fieldState }) => (
      <FieldShell label={label} hint={hint} error={fieldState.error?.message} required={required}>
        {({ inputId }) => <Segmented id={inputId} block value={field.value ?? ''} onChange={field.onChange} options={options} />}
      </FieldShell>
    )}
  />
);

/**
 * Value is an ISO date string ("YYYY-MM-DD"), the form the API uses. On phones it is the phone's own
 * date picker, which never runs off the screen (Bug A); larger screens keep the calendar popup.
 */
export const DateField = <T extends FieldValues>({
  control,
  name,
  label,
  hint,
  required,
  disabled,
  minDate,
  maxDate,
}: BaseFieldProps<T> & { minDate?: string; maxDate?: string }) => (
  <Controller
    control={control}
    name={name}
    render={({ field, fieldState }) => (
      <FieldShell label={label} hint={hint} error={fieldState.error?.message} required={required}>
        {({ inputId, describedBy, invalid }) => (
          <DateInput
            id={inputId}
            value={field.value}
            onChange={field.onChange}
            onBlur={field.onBlur}
            disabled={disabled}
            min={minDate}
            max={maxDate}
            invalid={invalid}
            describedBy={describedBy}
          />
        )}
      </FieldShell>
    )}
  />
);

/** Date of birth as Day / Month / Year (Bug A); the value is "YYYY-MM-DD" or null. */
export const BirthDateField = <T extends FieldValues>({ control, name, label, hint, required, disabled }: BaseFieldProps<T>) => (
  <Controller
    control={control}
    name={name}
    render={({ field, fieldState }) => (
      <FieldShell label={label} hint={hint} error={fieldState.error?.message} required={required}>
        {({ inputId, describedBy, invalid }) => (
          <BirthDateSelects id={inputId} value={field.value} onChange={field.onChange} invalid={invalid} describedBy={describedBy} disabled={disabled} />
        )}
      </FieldShell>
    )}
  />
);

export const CheckboxField = <T extends FieldValues>({ control, name, label, children }: BaseFieldProps<T> & { children?: ReactNode }) => (
  <Controller
    control={control}
    name={name}
    render={({ field, fieldState }) => (
      <div className="pp-field">
        <Checkbox
          checked={!!field.value}
          onChange={(e) => field.onChange(e.target.checked)}
          ref={field.ref}
          aria-invalid={!!fieldState.error}
          className={fieldState.error ? 'pp-checkbox--error' : undefined}
        >
          {label}
        </Checkbox>
        {children}
        {fieldState.error?.message && (
          <span className="pp-field__error" role="alert">
            {fieldState.error.message}
          </span>
        )}
      </div>
    )}
  />
);

/** Inline error block above a form's submit button (login, reset). */
export const FormAlert = ({ children }: { children: ReactNode }) =>
  children ? (
    <div className="pp-form-alert" role="alert">
      {children}
    </div>
  ) : null;
