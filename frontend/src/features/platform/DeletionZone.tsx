import { useState } from 'react';
import { Button } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { toast } from '../../app/navigation';
import { StatusBanner } from '../../components/StatusBanner';
import { ConfirmDangerModal, DownloadButton, ReasonModal } from '../../components/ui/controls';
import { formatDate } from '../../utils/format';
import { api, handleActionError, invalidatePlatform, keys, type GymDetail } from './api';

type Action = 'schedule' | 'cancel' | 'delete';

/** Which data and deletion rows a gym status shows (Design.md 8.8, 13.2.19). */
export const deletionActions = (status?: string) => ({
  exportData: status !== 'DELETED',
  schedule: status === 'BLOCKED',
  cancel: status === 'DELETION_SCHEDULED',
  delete: status === 'DELETION_SCHEDULED',
});

/** Scheduled or completed deletion, above the tabs. */
export const DeletionBanner = ({ gym }: { gym: GymDetail }) => {
  const { t } = useTranslation();
  if (gym.status === 'DELETION_SCHEDULED') {
    return (
      <StatusBanner tone="warning">
        {gym.deletionDueAt ? t('platform.deletion.dueBanner', { date: formatDate(gym.deletionDueAt) }) : t('platform.deletion.scheduledBanner')}
      </StatusBanner>
    );
  }
  if (gym.status === 'DELETED') {
    return <StatusBanner tone="warning">{t('platform.deletion.deletedBanner', { date: formatDate(gym.deletedAt) })}</StatusBanner>;
  }
  return null;
};

/** Export data, schedule or cancel the deletion, or delete permanently with the gym's exact name. */
export const DeletionZone = ({ gym }: { gym: GymDetail }) => {
  const { t } = useTranslation();
  const client = useQueryClient();
  const [open, setOpen] = useState<Action | null>(null);
  const allowed = deletionActions(gym.status);
  const settings = useQuery({ queryKey: keys.settings, queryFn: api.settings, enabled: allowed.schedule, staleTime: 5 * 60_000 });
  const retentionDays = settings.data?.deletionRetentionDays;

  const run = useMutation({
    mutationFn: ({ action, note }: { action: Action; note?: string }) => {
      if (action === 'delete') return http.delete<Schemas['GymDeletedDto']>(`/platform/gyms/${gym.id}`, { confirmName: gym.name });
      const path = action === 'schedule' ? 'schedule-deletion' : 'cancel-deletion';
      return http.patch<Schemas['GymDeletionStatusDto']>(`/platform/gyms/${gym.id}/${path}`, note ? { note } : undefined);
    },
    onSuccess: (_, { action }) => {
      toast.success(t(`platform.deletion.${action}Done`, { name: gym.name }));
      invalidatePlatform(client);
      setOpen(null);
    },
    onError: (error) => {
      handleActionError(error, client);
      setOpen(null);
    },
  });

  if (!allowed.exportData && !allowed.schedule && !allowed.cancel) return null;

  return (
    <section className="pp-surface pp-danger-zone pp-danger" aria-labelledby="pp-deletion-title">
      <h3 className="pp-section__title" id="pp-deletion-title">
        {t('platform.deletion.title')}
      </h3>
      {allowed.exportData && (
        <div className="pp-danger__row">
          <div className="pp-danger__text">
            <span className="pp-danger__label">{t('platform.deletion.export')}</span>
            <span className="pp-muted">{t('platform.deletion.exportDesc')}</span>
          </div>
          <DownloadButton url={`/platform/gyms/${gym.id}/export`} fileName={`pulseport-gym-${gym.id}-export.zip`} label={t('platform.deletion.download')} />
        </div>
      )}
      {allowed.schedule && (
        <div className="pp-danger__row">
          <div className="pp-danger__text">
            <span className="pp-danger__label">{t('platform.deletion.schedule')}</span>
            <span className="pp-muted">{t('platform.deletion.scheduleDesc')}</span>
          </div>
          <Button danger onClick={() => setOpen('schedule')}>
            {t('platform.deletion.schedule')}
          </Button>
        </div>
      )}
      {allowed.cancel && (
        <div className="pp-danger__row">
          <div className="pp-danger__text">
            <span className="pp-danger__label">{t('platform.deletion.cancel')}</span>
            <span className="pp-muted">{t('platform.deletion.cancelDesc')}</span>
          </div>
          <Button onClick={() => setOpen('cancel')}>{t('platform.deletion.cancel')}</Button>
        </div>
      )}
      {allowed.delete && (
        <div className="pp-danger__row">
          <div className="pp-danger__text">
            <span className="pp-danger__label">{t('platform.deletion.delete')}</span>
            <span className="pp-muted">{t('platform.deletion.deleteDesc')}</span>
          </div>
          <Button type="primary" danger onClick={() => setOpen('delete')}>
            {t('platform.deletion.delete')}
          </Button>
        </div>
      )}

      <ConfirmDangerModal
        open={open === 'schedule'}
        title={t('platform.deletion.scheduleTitle', { name: gym.name })}
        consequences={[
          t('platform.deletion.scheduleLocked'),
          retentionDays != null
            ? t('platform.deletion.scheduleAfter', { count: retentionDays })
            : t('platform.deletion.scheduleAfterSettings'),
          t('platform.deletion.scheduleCancel'),
        ]}
        confirmText={t('platform.deletion.schedule')}
        loading={run.isPending}
        onConfirm={() => run.mutate({ action: 'schedule' })}
        onCancel={() => setOpen(null)}
      />
      <ReasonModal
        open={open === 'cancel'}
        title={t('platform.deletion.cancelTitle', { name: gym.name })}
        description={t('platform.deletion.cancelHint')}
        actionLabel={t('platform.deletion.cancel')}
        label={t('platform.danger.note')}
        minLength={0}
        danger={false}
        loading={run.isPending}
        onSubmit={(note) => run.mutate({ action: 'cancel', note })}
        onCancel={() => setOpen(null)}
      />
      <ConfirmDangerModal
        open={open === 'delete'}
        title={t('platform.deletion.deleteTitle', { name: gym.name })}
        consequences={[t('platform.deletion.deleteAll'), t('platform.deletion.deleteAudit'), t('platform.deletion.deleteFinal')]}
        confirmText={t('platform.deletion.delete')}
        requireTyping={gym.name}
        loading={run.isPending}
        onConfirm={() => run.mutate({ action: 'delete' })}
        onCancel={() => setOpen(null)}
      />
    </section>
  );
};
