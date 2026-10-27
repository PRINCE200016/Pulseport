import { useState } from 'react';
import { Button } from 'antd';
import { CheckCircleOutlined, ExclamationCircleOutlined, SearchOutlined } from '@ant-design/icons';
import { useMutation } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { PulseHealth, type HealthDay } from '../../../native/pulseHealth';

/** The data the app reads, with its Health Connect read permission and how a day shows it (D74). */
const TYPES = [
  { key: 'steps', permission: 'android.permission.health.READ_STEPS', found: (d: HealthDay) => (d.steps ?? 0) > 0 },
  { key: 'sleep', permission: 'android.permission.health.READ_SLEEP', found: (d: HealthDay) => d.sleepMinutes != null },
  { key: 'heartRate', permission: 'android.permission.health.READ_RESTING_HEART_RATE', found: (d: HealthDay) => d.restingHeartRate != null },
  { key: 'calories', permission: 'android.permission.health.READ_ACTIVE_CALORIES_BURNED', found: (d: HealthDay) => d.activeCalories != null },
  { key: 'exercise', permission: 'android.permission.health.READ_EXERCISE', found: (d: HealthDay) => !!d.exercises?.length },
  { key: 'weight', permission: 'android.permission.health.READ_WEIGHT', found: (d: HealthDay) => d.weightKg != null },
] as const;

export type SyncCheckRow = { key: (typeof TYPES)[number]['key']; allowed: boolean; foundDays: number | null };

/**
 * Per data type: allowed or not, and on how many of the read days the phone has it. foundDays is
 * null when the days could not be read. Counted on the phone; nothing is stored or sent.
 */
export const diagnose = (granted: string[], days: HealthDay[] | null): SyncCheckRow[] =>
  TYPES.map((type) => ({
    key: type.key,
    allowed: granted.includes(type.permission),
    foundDays: days ? days.filter(type.found).length : null,
  }));

const DAYS = 7;

/**
 * "Check what syncs" in the Android app (D74): why a type does not arrive. Not allowed → Allow; allowed
 * but nothing in Health Connect → turn on the watch or sleep app's Health Connect sync.
 */
export const SyncCheck = () => {
  const { t } = useTranslation();
  const [result, setResult] = useState<{ rows: SyncCheckRow[]; readFailed: boolean } | null>(null);

  const check = useMutation({
    mutationFn: async () => {
      const { granted } = await PulseHealth.hasPermissions();
      // The app reads every type in one go, so one missing permission fails the whole read (APK 1.2 reads each type on its own)
      const days = await PulseHealth.readDays({ days: DAYS })
        .then((r) => r.days)
        .catch(() => null);
      return { rows: diagnose(granted, days), readFailed: days == null };
    },
    onSuccess: setResult,
  });
  const allow = useMutation({ mutationFn: () => PulseHealth.requestPermissions(), onSuccess: () => check.mutate() });

  const missing = result?.rows.some((r) => !r.allowed);
  const empty = result?.rows.filter((r) => r.allowed && r.foundDays === 0) ?? [];

  return (
    <div className="pp-sync-check">
      <Button icon={<SearchOutlined />} loading={check.isPending} onClick={() => check.mutate()}>
        {t('member.syncCheck.run')}
      </Button>
      {check.isError && <p className="pp-field__error">{t('member.syncCheck.failed')}</p>}
      {result && (
        <div className="pp-sync-check__result" aria-live="polite">
          <ul className="pp-sync-check__rows">
            {result.rows.map((r) => (
              <li key={r.key} className="pp-sync-check__row">
                <span>{t(`member.phoneSync.reads.${r.key}`)}</span>
                <span className={`pp-sync-check__state${r.allowed && r.foundDays !== 0 ? ' pp-sync-check__state--ok' : ''}`}>
                  {r.allowed && r.foundDays !== 0 ? <CheckCircleOutlined aria-hidden="true" /> : <ExclamationCircleOutlined aria-hidden="true" />}{' '}
                  {!r.allowed
                    ? t('member.syncCheck.notAllowed')
                    : r.foundDays == null
                      ? t('member.syncCheck.allowed')
                      : t('member.syncCheck.found', { count: r.foundDays, days: DAYS })}
                </span>
              </li>
            ))}
          </ul>
          {result.readFailed && <p className="pp-muted">{t('member.syncCheck.readFailed')}</p>}
          {missing && (
            <Button type="primary" loading={allow.isPending} onClick={() => allow.mutate()}>
              {t('member.syncCheck.allow')}
            </Button>
          )}
          {empty.length > 0 && (
            <>
              <p className="pp-muted">
                {t('member.syncCheck.noData', { types: empty.map((r) => t(`member.syncCheck.short.${r.key}`)).join(', ') })}
              </p>
              <Button onClick={() => void PulseHealth.openHealthConnect()}>{t('member.phoneSync.openHealthConnect')}</Button>
            </>
          )}
          {!missing && !empty.length && !result.readFailed && <p className="pp-muted">{t('member.syncCheck.allGood')}</p>}
        </div>
      )}
    </div>
  );
};
