import { useEffect, useState } from 'react';
import { App, Button, Skeleton } from 'antd';
import { CopyOutlined, PrinterOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { apiClient } from '../../api/axios';
import { toApiError } from '../../api/errors';
import { DownloadButton } from '../../components/ui/controls';
import { QueryError } from '../../components/ui/data';
import { Sheet } from '../../components/Sheet';

/**
 * A branch's member join QR for the platform admin (D96): large, Download PNG, Print (the A4
 * poster owners print), Copy link. Joining through it still waits for the owner or a branch admin.
 */
export const BranchJoinQr = ({
  gymId,
  branch,
  open,
  onClose,
}: {
  gymId: string;
  branch: { id?: number; name?: string; branchCode?: string; joinUrl?: string | null };
  open: boolean;
  onClose: () => void;
}) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const [printing, setPrinting] = useState(false);
  const base = `/platform/gyms/${gymId}/branches/${branch.id}`;
  const qr = useQuery({
    queryKey: ['platform', 'join-qr', gymId, branch.id],
    queryFn: async () => URL.createObjectURL((await apiClient.get<Blob>(`${base}/join-qr`, { responseType: 'blob' })).data),
    enabled: open,
    staleTime: Infinity,
  });
  useEffect(() => () => void (qr.data && URL.revokeObjectURL(qr.data)), [qr.data]);

  const print = async () => {
    setPrinting(true);
    try {
      const pdf = (await apiClient.get<Blob>(`${base}/join-qr-poster`, { responseType: 'blob' })).data;
      const href = URL.createObjectURL(pdf);
      // The browser's PDF viewer prints it; a blocked pop-up falls back to a download
      if (!window.open(href, '_blank', 'noopener')) {
        const link = document.createElement('a');
        link.href = href;
        link.download = `join-qr-${branch.branchCode ?? branch.id}.pdf`;
        link.click();
      }
      setTimeout(() => URL.revokeObjectURL(href), 60_000);
    } catch (error) {
      void message.error(toApiError(error).message ?? t('errors.generic'), 5);
    } finally {
      setPrinting(false);
    }
  };
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(branch.joinUrl ?? '');
      void message.success(t('platform.qr.copied'), 2);
    } catch {
      void message.error(t('platform.qr.notCopied'), 3);
    }
  };

  return (
    <Sheet open={open} onClose={onClose} title={t('platform.qr.title', { branch: branch.name ?? '' })}>
      <div className="pp-pqr">
        {qr.isLoading ? (
          <Skeleton.Image active className="pp-pqr__img" />
        ) : qr.error ? (
          <QueryError error={qr.error} onRetry={() => void qr.refetch()} />
        ) : (
          qr.data && <img src={qr.data} alt={t('platform.qr.alt', { branch: branch.name ?? '' })} className="pp-pqr__img" width={320} height={320} />
        )}
        <p className="pp-pqr__note">{t('platform.qr.note')}</p>
        {branch.joinUrl && <code className="pp-pqr__link">{branch.joinUrl}</code>}
        <div className="pp-pqr__actions">
          <DownloadButton url={`${base}/join-qr`} fileName={`join-qr-${branch.branchCode ?? branch.id}.png`} label={t('platform.qr.download')} block />
          <Button size="large" block icon={<PrinterOutlined />} loading={printing} onClick={() => void print()}>
            {t('platform.qr.print')}
          </Button>
          <Button size="large" block icon={<CopyOutlined />} disabled={!branch.joinUrl} onClick={() => void copy()}>
            {t('platform.qr.copy')}
          </Button>
        </div>
      </div>
    </Sheet>
  );
};
