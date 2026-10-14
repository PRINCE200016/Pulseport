import { useId, useState } from 'react';
import { Button, Input, Segmented } from 'antd';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { toast } from '../../../app/navigation';
import { PageHeader, PageSkeleton, Section } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { ConfirmDangerModal, DownloadButton } from '../../../components/ui/controls';
import { StatusBanner } from '../../../components/StatusBanner';
import { formatDay } from '../../../utils/format';
import { meKeys, useMyDeleteRequest, type MyDeletionRequestDto } from '../api';
import '../member.css';

type Format = 'xlsx' | 'json';

/** Profile › Your data: download a copy and ask for account deletion (Design.md 8.8, spec 12.1). */
export const DataPage = () => {
  const { t } = useTranslation();
  const [format, setFormat] = useState<Format>('xlsx');
  const request = useMyDeleteRequest();

  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.data.title')} back="/app/me" />
      <Section title={t('member.data.downloadTitle')}>
        <p className="pp-muted">{t('member.data.downloadBody')}</p>
        <div className="pp-data-format">
          <Segmented<Format>
            value={format}
            onChange={setFormat}
            options={[
              { value: 'xlsx', label: t('member.data.excel') },
              { value: 'json', label: t('member.data.json') },
            ]}
            aria-label={t('member.data.format')}
          />
        </div>
        <DownloadButton
          url={`/me/data-export?format=${format}`}
          fileName={`pulseport-my-data.${format}`}
          label={t('member.data.download')}
          type="primary"
          block
        />
      </Section>

      <Section title={t('member.data.deleteTitle')}>
        {request.isLoading ? (
          <PageSkeleton variant="form" />
        ) : request.error ? (
          <QueryError error={request.error} onRetry={() => void request.refetch()} />
        ) : (
          <DeleteAccount latest={request.data ?? null} />
        )}
      </Section>
    </div>
  );
};

/** Pending: says so and offers nothing. None or rejected: explains, takes an optional reason, confirms. */
const DeleteAccount = ({ latest }: { latest: MyDeletionRequestDto | null }) => {
  const { t } = useTranslation();
  const client = useQueryClient();
  const reasonId = useId();
  const [reason, setReason] = useState('');
  const [confirming, setConfirming] = useState(false);

  const send = useMutation({
    mutationFn: () => http.post<MyDeletionRequestDto>('/me/delete-request', { reason: reason.trim() || undefined }),
    onSuccess: (created) => {
      client.setQueryData(meKeys.deleteRequest, created);
      setConfirming(false);
      setReason('');
      toast.success(t('member.data.sent'));
    },
    onError: (error) => {
      setConfirming(false);
      const apiError = toApiError(error);
      if (apiError.code === 'OFFLINE') return;
      // DUPLICATE: a request was sent meanwhile (another device); show it
      if (apiError.code === 'DUPLICATE') void client.invalidateQueries({ queryKey: meKeys.deleteRequest });
      toast.error(apiError.message ?? t('errors.generic'));
    },
  });

  if (latest?.status === 'PENDING') {
    return <StatusBanner tone="info">{t('member.data.pending', { date: formatDay(latest.requestedAt) })}</StatusBanner>;
  }

  return (
    <>
      {latest?.status === 'REJECTED' && (
        <StatusBanner tone="warning">
          {t('member.data.rejected', { date: formatDay(latest.processedAt) })}
          {latest.rejectionReason && ` ${t('member.data.rejectedReason', { reason: latest.rejectionReason })}`}
        </StatusBanner>
      )}
      <p className="pp-muted">{t('member.data.deleteBody')}</p>
      <div className="pp-field">
        <label className="pp-field__label" htmlFor={reasonId}>
          {t('member.data.reason')} <span className="pp-field__optional">{t('form.optional')}</span>
        </label>
        <Input.TextArea id={reasonId} value={reason} onChange={(e) => setReason(e.target.value)} maxLength={500} showCount autoSize={{ minRows: 2, maxRows: 5 }} />
      </div>
      <Button danger size="large" block onClick={() => setConfirming(true)}>
        {t('member.data.request')}
      </Button>
      <ConfirmDangerModal
        open={confirming}
        title={t('member.data.confirmTitle')}
        consequences={[t('member.data.consequenceReview'), t('member.data.consequenceData'), t('member.data.consequenceMemberships')]}
        confirmText={t('member.data.confirm')}
        loading={send.isPending}
        onConfirm={() => send.mutate()}
        onCancel={() => setConfirming(false)}
      />
    </>
  );
};

export default DataPage;
