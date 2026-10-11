import { useCallback, useEffect, useState, type ReactNode } from 'react';
import { useBlocker, useNavigate } from 'react-router-dom';
import { App, Button, Modal } from 'antd';
import { useTranslation } from 'react-i18next';
import { z } from 'zod';
import type { Control, FieldPath, FieldValues } from 'react-hook-form';
import { toApiError, type ApiError } from '../../api/errors';
import { useIsPhone } from '../../components/ui/data';
import { Sheet } from '../../components/Sheet';
import { TextField } from '../../components/form/form';
import { formatNumber } from '../../utils/format';
import './owner.css';

/** Indian mobile number, same rule as the backend (ValidationPatterns.INDIAN_MOBILE). */
export const MOBILE = /^[6-9]\d{9}$/;

/** Zod helpers whose messages follow the UI language. */
export const useRules = () => {
  const { t } = useTranslation();
  const required = (max: number, min = 1) =>
    z
      .string()
      .trim()
      .min(1, t('form.required'))
      .min(min, t('owner.form.minLength', { min }))
      .max(max, t('owner.form.maxLength', { max }));
  return {
    t,
    required,
    optionalText: (max: number) => z.string().trim().max(max, t('owner.form.maxLength', { max })).optional(),
    email: z.string().trim().min(1, t('form.required')).max(160, t('owner.form.maxLength', { max: 160 })).email(t('form.invalidEmail')),
    phone: z.string().trim().regex(MOBILE, t('form.invalidPhone')),
    optionalPhone: z
      .string()
      .trim()
      .optional()
      .refine((v) => !v || MOBILE.test(v), t('form.invalidPhone')),
  };
};

/** 10-digit mobile with the fixed +91 prefix and the numeric phone keyboard (Design.md 6.5). */
export const PhoneField = <T extends FieldValues>(props: { control: Control<T>; name: FieldPath<T>; label: string; required?: boolean; hint?: string }) => (
  <TextField
    {...props}
    type="tel"
    inputMode="numeric"
    autoComplete="tel-national"
    maxLength={10}
    spellCheck={false}
    addonBefore="+91"
  />
);

/** Key-value details; values wrap, never overflow. */
export const Kv = ({ items }: { items: [string, ReactNode][] }) => (
  <dl className="pp-kv">
    {items.map(([label, value]) => (
      <div key={label}>
        <dt>{label}</dt>
        <dd>{value ?? '-'}</dd>
      </div>
    ))}
  </dl>
);

interface PlanLimitMeterProps {
  used: number | undefined;
  max: number | null | undefined;
  /** i18n key with {{used}} / {{max}}, e.g. owner.meter.branches. */
  labelKey: string;
}

/** "2 of 3 branches used" with a bar; at the limit it turns to warning (Design.md 7.3). */
export const PlanLimitMeter = ({ used = 0, max, labelKey }: PlanLimitMeterProps) => {
  const { t } = useTranslation();
  const unlimited = max == null;
  const ratio = unlimited || !max ? 0 : Math.min(1, used / max);
  const full = !unlimited && used >= (max ?? 0);
  return (
    <div className={`pp-limit${full ? ' pp-limit--full' : ''}`}>
      <span className="pp-limit__label">
        {unlimited
          ? t(`${labelKey}Unlimited`, { used: formatNumber(used) })
          : t(labelKey, { used: formatNumber(used), max: formatNumber(max), count: max })}
      </span>
      {!unlimited && (
        <span
          className="pp-limit__track"
          role="progressbar"
          aria-valuemin={0}
          aria-valuemax={max ?? 0}
          aria-valuenow={used}
          aria-label={t(labelKey, { used, max, count: max })}
        >
          <span className="pp-limit__fill" style={{ transform: `scaleX(${ratio})` }} />
        </span>
      )}
      {full && <span className="pp-limit__note">{t('owner.meter.atLimit')}</span>}
    </div>
  );
};

/** PLAN_LIMIT_REACHED: bottom sheet on phone, modal from md, with the API message (Design.md 9). */
export const PlanLimitDialog = ({ message, onClose }: { message: string | null; onClose: () => void }) => {
  const { t } = useTranslation();
  const phone = useIsPhone();
  const body = (
    <div className="pp-form-stack">
      <p className="pp-plan-limit__message">{message}</p>
      <p className="pp-muted">{t('owner.limit.contact')}</p>
    </div>
  );
  const footer = (
    <div className="pp-sheet-footer">
      <Button type="primary" size="large" onClick={onClose}>
        {t('owner.limit.ok')}
      </Button>
    </div>
  );
  return phone ? (
    <Sheet open={!!message} onClose={onClose} title={t('owner.limit.title')} footer={footer}>
      {body}
    </Sheet>
  ) : (
    <Modal open={!!message} onCancel={onClose} title={t('owner.limit.title')} footer={footer} destroyOnHidden>
      {body}
    </Modal>
  );
};

/**
 * Error handling shared by owner mutations (Design.md 9): PLAN_LIMIT_REACHED opens the limit dialog,
 * INVALID_STATUS_TRANSITION toasts the API message and refetches, anything else toasts.
 */
export const useOwnerErrors = (refetch?: () => void) => {
  const { message } = App.useApp();
  const { t } = useTranslation();
  const [limitMessage, setLimitMessage] = useState<string | null>(null);
  const handle = useCallback(
    (error: unknown): ApiError => {
      const apiError = toApiError(error);
      if (apiError.code === 'PLAN_LIMIT_REACHED') setLimitMessage(apiError.message ?? t('owner.limit.title'));
      else {
        if (apiError.code === 'INVALID_STATUS_TRANSITION') refetch?.();
        if (apiError.code !== 'OFFLINE') void message.error(apiError.code === 'NETWORK_ERROR' ? t('errors.network') : (apiError.message ?? t('errors.generic')), 5);
      }
      return apiError;
    },
    [message, refetch, t],
  );
  const dialog = <PlanLimitDialog message={limitMessage} onClose={() => setLimitMessage(null)} />;
  return { handle, dialog };
};

/**
 * Closing a route-backed sheet. After a save the form is no longer dirty, but the unsaved-changes
 * blocker only sees that after a render, so the navigation waits for the next effect.
 */
export const useSheetClose = (to: string) => {
  const navigate = useNavigate();
  const [saved, setSaved] = useState(false);
  useEffect(() => {
    if (saved) navigate(to);
  }, [saved, navigate, to]);
  return { saved, close: () => navigate(to), closeAfterSave: () => setSaved(true) };
};

/** Unsaved-changes guard for a full-page form (the sheets get it from ResponsiveSheet). */
export const useUnsavedGuard = (dirty: boolean) => {
  const { t } = useTranslation();
  const { modal } = App.useApp();
  const blocker = useBlocker(({ currentLocation, nextLocation }) => dirty && currentLocation.pathname !== nextLocation.pathname);
  useEffect(() => {
    if (blocker.state !== 'blocked') return;
    modal.confirm({
      title: t('unsaved.title'),
      content: t('unsaved.body'),
      okText: t('unsaved.leave'),
      cancelText: t('unsaved.stay'),
      okButtonProps: { danger: true },
      onOk: () => blocker.proceed(),
      onCancel: () => blocker.reset(),
    });
  }, [blocker, modal, t]);
};
