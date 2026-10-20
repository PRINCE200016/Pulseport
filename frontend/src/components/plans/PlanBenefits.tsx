import { useId } from 'react';
import { Button, Input } from 'antd';
import { CheckCircleFilled, CloseOutlined, PlusOutlined } from '@ant-design/icons';
import { Controller, type Control, type FieldPath, type FieldValues } from 'react-hook-form';
import { z } from 'zod';
import type { TFunction } from 'i18next';
import { useTranslation } from 'react-i18next';
import './planBenefits.css';

// Plan descriptions and benefits (D47). Same limits as the backend (PlanBenefits.java).
export const BENEFITS_MAX = 12;
export const BENEFIT_LENGTH = 80;
export const DESCRIPTION_LENGTH = 200;

/** Quick-add suggestions per plan kind; the label is saved as typed, in the admin's language. */
const SUGGESTIONS = {
  membership: ['locker', 'steam', 'trainer', 'diet', 'classes', 'towel', 'parking', 'bodyCheck', 'guestPass'],
  subscription: ['support', 'welcomePage', 'welcomeKits', 'reminders', 'reports', 'import', 'onboarding', 'export'],
} as const;
export type BenefitKind = keyof typeof SUGGESTIONS;

export const benefitsSchema = (t: TFunction) =>
  z
    .array(z.string().max(BENEFIT_LENGTH, t('plans.benefitTooLong', { count: BENEFIT_LENGTH })))
    .max(BENEFITS_MAX, t('plans.benefitsMax', { count: BENEFITS_MAX }));

export const descriptionSchema = (t: TFunction) =>
  z.string().max(DESCRIPTION_LENGTH, t('plans.descriptionTooLong', { count: DESCRIPTION_LENGTH })).optional();

/** Trimmed, blank lines dropped, repeats removed ignoring case (the backend does the same). */
export const cleanBenefits = (benefits: string[] | undefined | null): string[] => {
  const seen = new Set<string>();
  const out: string[] = [];
  for (const raw of benefits ?? []) {
    const text = raw.trim().replace(/\s+/g, ' ');
    const key = text.toLocaleLowerCase();
    if (text && !seen.has(key)) {
      seen.add(key);
      out.push(text);
    }
  }
  return out;
};

export const cleanDescription = (description: string | undefined | null) => description?.trim() || null;

interface BenefitsFieldProps<T extends FieldValues> {
  control: Control<T>;
  name: FieldPath<T>;
  kind: BenefitKind;
}

/** One input per benefit with remove buttons, Add benefit, and suggestion chips (D47). */
export const BenefitsField = <T extends FieldValues>({ control, name, kind }: BenefitsFieldProps<T>) => {
  const { t } = useTranslation();
  const id = useId();
  return (
    <Controller
      control={control}
      name={name}
      render={({ field, fieldState }) => {
        const list: string[] = Array.isArray(field.value) ? field.value : [];
        const set = (next: string[]) => field.onChange(next);
        const full = list.length >= BENEFITS_MAX;
        const taken = new Set(list.map((b) => b.trim().toLocaleLowerCase()));
        const suggestions = SUGGESTIONS[kind]
          .map((code) => t(`plans.suggest.${kind}.${code}`))
          .filter((label) => !taken.has(label.toLocaleLowerCase()));
        const itemErrors = Array.isArray(fieldState.error) ? fieldState.error : [];
        const error = fieldState.error?.message ?? itemErrors.find((e) => e?.message)?.message;
        return (
          <fieldset className="pp-field pp-benefits-field" aria-describedby={`${id}-hint${error ? ` ${id}-error` : ''}`}>
            <legend className="pp-field__label">
              {t('plans.benefits')} <span className="pp-field__optional">{t('form.optional')}</span>
            </legend>
            <span id={`${id}-hint`} className="pp-field__hint">
              {t(`plans.benefitsHint.${kind}`, { count: BENEFITS_MAX })}
            </span>
            {list.length > 0 && (
              <ol className="pp-benefits-field__list">
                {list.map((benefit, index) => (
                  <li key={index} className="pp-benefits-field__row">
                    <CheckCircleFilled className="pp-benefits-field__tick" aria-hidden="true" />
                    <Input
                      value={benefit}
                      maxLength={BENEFIT_LENGTH}
                      aria-label={t('plans.benefitN', { n: index + 1 })}
                      status={itemErrors[index] ? 'error' : undefined}
                      onChange={(event) => set(list.map((b, i) => (i === index ? event.target.value : b)))}
                      onBlur={field.onBlur}
                    />
                    <Button
                      type="text"
                      icon={<CloseOutlined />}
                      aria-label={t('plans.removeBenefit', { text: benefit || t('plans.benefitN', { n: index + 1 }) })}
                      onClick={() => set(list.filter((_, i) => i !== index))}
                    />
                  </li>
                ))}
              </ol>
            )}
            <Button icon={<PlusOutlined />} disabled={full} onClick={() => set([...list, ''])} className="pp-benefits-field__add">
              {full ? t('plans.benefitsFull', { count: BENEFITS_MAX }) : t('plans.addBenefit')}
            </Button>
            {!full && suggestions.length > 0 && (
              <div className="pp-benefits-field__suggest">
                <span className="pp-benefits-field__suggest-label">{t('plans.suggestions')}</span>
                <div className="pp-benefits-field__chips">
                  {suggestions.map((label) => (
                    <button key={label} type="button" className="pp-chip-button pp-pressable" onClick={() => set([...list, label])}>
                      <PlusOutlined aria-hidden="true" /> {label}
                    </button>
                  ))}
                </div>
              </div>
            )}
            {error && (
              <span id={`${id}-error`} className="pp-field__error" role="alert">
                {error}
              </span>
            )}
          </fieldset>
        );
      }}
    />
  );
};

/** What a plan includes, as a ticked list (D47). Renders nothing for an empty list. */
export const BenefitList = ({ benefits, className }: { benefits?: string[] | null; className?: string }) => {
  if (!benefits?.length) return null;
  return (
    <ul className={['pp-benefits', className].filter(Boolean).join(' ')}>
      {benefits.map((benefit) => (
        <li key={benefit}>
          <CheckCircleFilled aria-hidden="true" />
          <span>{benefit}</span>
        </li>
      ))}
    </ul>
  );
};
