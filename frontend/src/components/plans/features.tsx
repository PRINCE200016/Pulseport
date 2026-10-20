import type { ReactNode } from 'react';
import { Checkbox } from 'antd';
import { Controller, type Control, type FieldPath, type FieldValues } from 'react-hook-form';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { CheckCircleFilled, LockOutlined, MinusCircleOutlined } from '@ant-design/icons';
import { http } from '../../api/http';
import { useAuthStore, type AuthUser } from '../../store/authStore';
import './planBenefits.css';

/** Phase 7 features a PulsePort plan can include (D48), in display order. */
export const PLAN_FEATURES = [
  'ENQUIRIES',
  'SELF_CHECK_IN',
  'FREEZE',
  'PERSONAL_TRAINING',
  'CLASSES',
  'WORKOUT_PLANS',
  'REFERRALS',
  'STAFF_ATTENDANCE',
  'MONEY_DASHBOARD',
  'WHATSAPP_TOOLS',
  'HEALTH_SYNC',
] as const;
export type PlanFeature = (typeof PLAN_FEATURES)[number];

/** The signed-in gym user's plan features, from GET /auth/me (cached for the session). */
export const usePlanFeatures = () => {
  const user = useAuthStore((s) => s.user);
  const me = useQuery({
    queryKey: ['auth', 'me'],
    queryFn: () => http.get<AuthUser>('/auth/me'),
    enabled: !!user && user.role !== 'PLATFORM_ADMIN',
    staleTime: 10 * 60_000,
  });
  const features = (me.data?.planFeatures ?? null) as PlanFeature[] | null;
  return {
    loading: me.isLoading,
    /** Unknown while loading: treat as allowed so screens do not flash an upgrade card. */
    has: (feature: PlanFeature) => (features == null ? true : features.includes(feature)),
  };
};

/** Shown instead of a screen whose feature the gym's plan does not include (D48). */
export const UpgradeCard = ({ feature }: { feature?: PlanFeature }) => {
  const { t } = useTranslation();
  const role = useAuthStore((s) => s.user?.role);
  return (
    <section className="pp-upgrade" role="status">
      <span className="pp-upgrade__icon" aria-hidden="true">
        <LockOutlined />
      </span>
      <h2 className="pp-upgrade__title">{feature ? t(`plans.feature.${feature}.title`) : t('plans.upgrade.title')}</h2>
      <p className="pp-upgrade__body">{feature ? t(`plans.feature.${feature}.desc`) : null}</p>
      <p className="pp-upgrade__note">{role === 'GYM_OWNER' ? t('plans.upgrade.owner') : t('plans.upgrade.staff')}</p>
    </section>
  );
};

/** Renders the screen when the plan includes the feature, else the upgrade card. */
export const FeatureGate = ({ feature, children }: { feature: PlanFeature; children: ReactNode }) => {
  const { has } = usePlanFeatures();
  return has(feature) ? <>{children}</> : <UpgradeCard feature={feature} />;
};

/** Included features with ticks; with `showMissing`, the others follow muted. */
export const FeatureList = ({ features, showMissing = false }: { features?: string[] | null; showMissing?: boolean }) => {
  const { t } = useTranslation();
  const included = PLAN_FEATURES.filter((f) => features?.includes(f));
  const missing = showMissing ? PLAN_FEATURES.filter((f) => !features?.includes(f)) : [];
  if (!included.length && !missing.length) return null;
  return (
    <ul className="pp-benefits pp-feature-list">
      {included.map((f) => (
        <li key={f}>
          <CheckCircleFilled aria-hidden="true" />
          <span>{t(`plans.feature.${f}.title`)}</span>
        </li>
      ))}
      {missing.map((f) => (
        <li key={f} className="pp-feature-list__missing">
          <MinusCircleOutlined aria-hidden="true" />
          <span>
            {t(`plans.feature.${f}.title`)}
            <span className="pp-visually-hidden"> {t('plans.notIncluded')}</span>
          </span>
        </li>
      ))}
    </ul>
  );
};

interface FeaturesFieldProps<T extends FieldValues> {
  control: Control<T>;
  name: FieldPath<T>;
}

/** Ticks for the Phase 7 features of a subscription plan (Platform Admin, D48). */
export const FeaturesField = <T extends FieldValues>({ control, name }: FeaturesFieldProps<T>) => {
  const { t } = useTranslation();
  return (
    <Controller
      control={control}
      name={name}
      render={({ field }) => {
        const value: string[] = Array.isArray(field.value) ? field.value : [];
        const all = PLAN_FEATURES.every((f) => value.includes(f));
        return (
          <fieldset className="pp-field pp-benefits-field">
            <legend className="pp-field__label">{t('plans.featuresLabel')}</legend>
            <span className="pp-field__hint">{t('plans.featuresHint')}</span>
            <Checkbox checked={all} indeterminate={!all && value.length > 0} onChange={(e) => field.onChange(e.target.checked ? [...PLAN_FEATURES] : [])}>
              {t('plans.allFeatures')}
            </Checkbox>
            <div className="pp-feature-picker">
              {PLAN_FEATURES.map((f) => (
                <Checkbox
                  key={f}
                  checked={value.includes(f)}
                  onChange={(e) => field.onChange(e.target.checked ? PLAN_FEATURES.filter((x) => x === f || value.includes(x)) : value.filter((x) => x !== f))}
                >
                  {t(`plans.feature.${f}.title`)}
                </Checkbox>
              ))}
            </div>
          </fieldset>
        );
      }}
    />
  );
};
