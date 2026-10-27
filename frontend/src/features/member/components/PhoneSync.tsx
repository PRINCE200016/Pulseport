import { useState } from 'react';
import { App, Button, Modal, Switch } from 'antd';
import { MobileOutlined, SyncOutlined } from '@ant-design/icons';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { Section } from '../../../components/ui/Page';
import { formatDay, formatRelative } from '../../../utils/format';
import { healthSyncKey, syncFromPhone, useHealthSyncStatus, type KeptManual } from '../../../native/healthSync';
import { isNativeApp, PulseHealth } from '../../../native/pulseHealth';
import { SyncCheck } from './SyncCheck';

type DeviceDto = Schemas['HealthSyncDeviceDto'];

/** What the app reads; shown before Android's permission screen (M7.12). */
const READS = ['steps', 'sleep', 'heartRate', 'calories', 'exercise', 'weight'] as const;

/**
 * Settings › Sync from phone (M7.12, D49). In the Android app: a switch that explains, asks for the
 * Health Connect permissions, registers the phone and starts the background job. In the browser:
 * how to get it, and a way to stop a phone that is syncing.
 */
export const PhoneSyncSection = ({ consent }: { consent: boolean }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const native = isNativeApp();
  const status = useHealthSyncStatus();
  const [explain, setExplain] = useState(false);
  // After Sync now: the member's own entries the phone did not overwrite (D74)
  const [kept, setKept] = useState<KeptManual[]>([]);
  const fail = (error: unknown) => void message.error(toApiError(error).message ?? t('errors.generic'), 5);

  const enable = useMutation({
    mutationFn: async () => {
      const availability = await PulseHealth.isAvailable();
      if (!availability.available) throw new Error('HEALTH_CONNECT_MISSING');
      const permissions = await PulseHealth.requestPermissions();
      if (!permissions.allGranted && !permissions.granted.length) throw new Error('PERMISSION_DENIED');
      const device = await http.post<DeviceDto>('/me/health-sync/device', { deviceName: t('member.phoneSync.deviceName') });
      await PulseHealth.setBackgroundSync({ enabled: true, token: device.token, baseUrl: window.location.origin });
      await syncFromPhone(client).catch(() => undefined);
      return device;
    },
    onSuccess: () => {
      setExplain(false);
      void message.success(t('member.phoneSync.on'), 3);
      void client.invalidateQueries({ queryKey: healthSyncKey });
    },
    onError: (error) => {
      setExplain(false);
      if (error instanceof Error && error.message === 'HEALTH_CONNECT_MISSING') {
        Modal.confirm({
          title: t('member.phoneSync.missingTitle'),
          content: t('member.phoneSync.missingBody'),
          okText: t('member.phoneSync.openHealthConnect'),
          cancelText: t('common.cancel'),
          onOk: () => PulseHealth.openHealthConnect(),
        });
      } else if (error instanceof Error && error.message === 'PERMISSION_DENIED') {
        void message.warning(t('member.phoneSync.denied'), 6);
      } else fail(error);
    },
  });

  const disable = useMutation({
    mutationFn: async () => {
      await http.delete('/me/health-sync/device');
      if (native) await PulseHealth.setBackgroundSync({ enabled: false }).catch(() => undefined);
    },
    onSuccess: () => {
      void message.success(t('member.phoneSync.off'), 3);
      void client.invalidateQueries({ queryKey: healthSyncKey });
    },
    onError: fail,
  });

  const now = useMutation({
    mutationFn: () => syncFromPhone(client),
    onSuccess: (result) => {
      setKept(result?.keptManual ?? []);
      void client.invalidateQueries({ queryKey: healthSyncKey });
    },
    onError: fail,
  });

  const s = status.data;
  if (!s?.available) return null;
  const last = s.lastSyncAt ? t('member.phoneSync.last', { when: formatRelative(s.lastSyncAt) }) : t('member.phoneSync.never');
  return (
    <Section title={t('member.phoneSync.title')} id="pp-phone-sync">
      <div className="pp-setting">
        <div className="pp-setting__head">
          <label className="pp-setting__label" htmlFor="pp-phone-sync-switch">
            <MobileOutlined aria-hidden="true" /> {t('member.phoneSync.label')}
          </label>
          {native && (
            <Switch
              id="pp-phone-sync-switch"
              checked={!!s.enabled}
              disabled={!consent}
              loading={enable.isPending || disable.isPending}
              onChange={(on) => (on ? setExplain(true) : disable.mutate())}
            />
          )}
        </div>
        <p className="pp-field__hint">
          {!consent ? t('member.phoneSync.needsConsent') : native ? t('member.phoneSync.hint') : t('member.phoneSync.webHint')}
        </p>
        {s.enabled && (
          <p className="pp-muted pp-phone-sync__status" role="status">
            {[s.deviceName, last].filter(Boolean).join(' · ')}
          </p>
        )}
        <div className="pp-phone-sync__actions">
          {native && s.enabled && (
            <Button icon={<SyncOutlined />} loading={now.isPending} onClick={() => now.mutate()}>
              {t('member.phoneSync.now')}
            </Button>
          )}
          {!native && s.enabled && (
            <Button danger loading={disable.isPending} onClick={() => disable.mutate()}>
              {t('member.phoneSync.stop')}
            </Button>
          )}
        </div>
        {kept.length > 0 && (
          <ul className="pp-phone-sync__kept" aria-live="polite">
            {kept.map((k) => (
              <li key={`${k.date}-${k.field}`}>
                {t('member.phoneSync.kept', { what: t(`member.syncCheck.short.${k.field === 'STEPS' ? 'steps' : k.field === 'SLEEP' ? 'sleep' : 'weight'}`), date: formatDay(k.date) })}
              </li>
            ))}
          </ul>
        )}
        {native && s.enabled && <SyncCheck />}
      </div>
      <Modal
        open={explain}
        title={t('member.phoneSync.explainTitle')}
        okText={t('member.phoneSync.continue')}
        cancelText={t('common.cancel')}
        confirmLoading={enable.isPending}
        onOk={() => enable.mutate()}
        onCancel={() => setExplain(false)}
      >
        <p>{t('member.phoneSync.explainBody')}</p>
        <ul className="pp-phone-sync__reads">
          {READS.map((r) => (
            <li key={r}>{t(`member.phoneSync.reads.${r}`)}</li>
          ))}
        </ul>
        <p className="pp-muted">{t('member.phoneSync.explainTyped')}</p>
      </Modal>
    </Section>
  );
};
