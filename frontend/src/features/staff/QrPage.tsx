import { useEffect } from 'react';
import { Skeleton } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { apiClient } from '../../api/axios';
import { toApiError } from '../../api/errors';
import { PageHeader } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { DownloadButton } from '../../components/ui/controls';
import { usePlanFeatures } from '../../components/plans/features';
import { useAuthStore } from '../../store/authStore';
import { useDashboard } from './api';
import './staff.css';

/** /branch/qr: preview of the branch's join QR plus the PNG and poster downloads (Design.md 8.4). */
export const QrPage = () => {
  const features = usePlanFeatures();
  const { t } = useTranslation();
  const branchId = useAuthStore((s) => s.user?.branchId);
  const branchName = useDashboard('').data?.branchName;
  const qr = useQuery({
    queryKey: ['staff', 'qr', branchId],
    queryFn: async () => URL.createObjectURL((await apiClient.get<Blob>(`/manage/branches/${branchId}/qr`, { responseType: 'blob' })).data),
    enabled: !!branchId,
    staleTime: Infinity,
  });
  useEffect(() => () => void (qr.data && URL.revokeObjectURL(qr.data)), [qr.data]);
  const name = `pulseport-branch-${branchId}`;

  return (
    <div className="pp-page">
      <PageHeader title={t('staff.qr.title')} subtitle={branchName} />
      <div className="pp-qr-layout">
        <figure className="pp-qr-poster" aria-label={t('staff.qr.previewLabel')}>
          <p className="pp-qr-poster__headline">{t('staff.qr.scanToJoin')}</p>
          {branchName && <p className="pp-qr-poster__branch">{branchName}</p>}
          {qr.isLoading ? (
            <Skeleton.Image active className="pp-qr-poster__img" />
          ) : qr.error ? (
            toApiError(qr.error).code === 'NOT_FOUND' ? (
              <p className="pp-muted">{t('staff.qr.notFound')}</p>
            ) : (
              <QueryError error={qr.error} onRetry={() => void qr.refetch()} />
            )
          ) : (
            qr.data && <img src={qr.data} alt={t('staff.qr.alt', { branch: branchName ?? '' })} className="pp-qr-poster__img" width={512} height={512} />
          )}
          <figcaption className="pp-qr-poster__steps">{t('staff.qr.steps')}</figcaption>
        </figure>
        <div className="pp-qr-actions">
          <DownloadButton url={`/manage/branches/${branchId}/qr-poster`} fileName={`${name}-poster.pdf`} label={t('staff.qr.downloadPoster')} type="primary" block />
          <DownloadButton url={`/manage/branches/${branchId}/qr`} fileName={`${name}-qr.png`} label={t('staff.qr.downloadQr')} block />
          <p className="pp-muted">{t('staff.qr.tipPrint')}</p>
          <p className="pp-muted">{t('staff.qr.tipFixed')}</p>
          {features.has('SELF_CHECK_IN') && (
            <div className="pp-checkin-qr">
              <h2 className="pp-section__title">{t('staff.qr.checkInTitle')}</h2>
              <p className="pp-muted">{t('staff.qr.checkInHint')}</p>
              <DownloadButton url={`/manage/branches/${branchId}/checkin-poster`} fileName={`${name}-check-in-poster.pdf`} label={t('staff.qr.checkInPoster')} block />
              <DownloadButton url={`/manage/branches/${branchId}/checkin-qr`} fileName={`${name}-check-in-qr.png`} label={t('staff.qr.checkInQr')} block />
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
