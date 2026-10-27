import { useState } from 'react';
import { App, Button } from 'antd';
import { FileTextOutlined } from '@ant-design/icons';
import { Capacitor } from '@capacitor/core';
import { useTranslation } from 'react-i18next';
import { apiClient } from '../../api/axios';
import { toApiError } from '../../api/errors';
import { http } from '../../api/http';
import i18n from '../../i18n/i18n';

/** Payment modes of a membership payment (#4, D70). */
export const PAYMENT_MODES = ['CASH', 'UPI', 'CARD', 'BANK', 'OTHER'] as const;
export type PaymentMode = (typeof PAYMENT_MODES)[number];

/** Staff read receipts under /manage, members their own under /me. */
type Scope = 'manage' | 'me';

const lang = () => (i18n.resolvedLanguage === 'hi' ? 'hi' : 'en');

/**
 * Capacitor opens a URL on another host with Android (browser or PDF viewer); one on the app's
 * own host would load inside the WebView, which cannot show a PDF.
 */
export const opensOutsideApp = (url: string) => {
  try {
    return new URL(url).host !== window.location.host;
  } catch {
    return false;
  }
};

/** The phone's share sheet with the PDF when the browser can share files, else a download. */
export const shareOrDownload = async (blob: Blob, fileName: string, title: string): Promise<'shared' | 'cancelled' | 'downloaded'> => {
  const file = new File([blob], fileName, { type: 'application/pdf' });
  if (navigator.canShare?.({ files: [file] })) {
    try {
      await navigator.share({ files: [file], title });
      return 'shared';
    } catch (error) {
      if ((error as DOMException)?.name === 'AbortError') return 'cancelled';
      // Share failed for another reason: fall through to the download
    }
  }
  const href = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = href;
  link.download = fileName;
  link.click();
  setTimeout(() => URL.revokeObjectURL(href), 1000);
  return 'downloaded';
};

/** The error of a blob request: its body is still the JSON envelope. */
const blobErrorMessage = async (error: unknown) => {
  const body = (error as { response?: { data?: Blob } }).response?.data;
  if (body instanceof Blob) {
    try {
      return (JSON.parse(await body.text()) as { message?: string }).message;
    } catch {
      // not JSON
    }
  }
  return toApiError(error).message;
};

/**
 * "Receipt R00042" on a paid membership (#4, D70): shares or downloads the PDF in the browser; in
 * the Android app it opens a fresh 5-minute link outside the app. A payment receipt, not an invoice.
 */
export const ReceiptButton = ({ scope, membershipId, receiptNo }: { scope: Scope; membershipId: number; receiptNo: string }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const [busy, setBusy] = useState(false);

  const open = async () => {
    setBusy(true);
    try {
      if (Capacitor.isNativePlatform()) {
        // Asked for at the tap and used at once; never kept
        const link = await http.post<{ url: string; expiresAt: string }>(`/${scope}/memberships/${membershipId}/receipt-link`, undefined, {
          params: { lang: lang() },
        });
        if (opensOutsideApp(link.url)) window.location.assign(link.url);
        else void message.info(t('receipt.openInBrowser'), 6);
        return;
      }
      const response = await apiClient.get<Blob>(`/${scope}/memberships/${membershipId}/receipt`, { responseType: 'blob', params: { lang: lang() } });
      await shareOrDownload(response.data, `receipt-${receiptNo}.pdf`, t('receipt.shareTitle', { no: receiptNo }));
    } catch (error) {
      void message.error((await blobErrorMessage(error)) ?? t('errors.generic'), 5);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Button icon={<FileTextOutlined />} loading={busy} onClick={() => void open()} aria-label={t('receipt.button', { no: receiptNo })}>
      {t('receipt.short')}
    </Button>
  );
};

/** A membership's payment fields (D70), newer than docs/openapi.json. */
export type PaidFields = { paymentMode?: string | null; receiptNo?: string | null };
export const paid = (m: object) => m as PaidFields;

/** "Cash · R00042", or "—" for payments recorded before receipts (#4). */
export const usePaymentText = () => {
  const { t } = useTranslation();
  return (m: { paymentMode?: string | null; receiptNo?: string | null }) =>
    m.paymentMode == null ? '—' : [t(`receipt.mode.${m.paymentMode}`), m.receiptNo].filter(Boolean).join(' · ');
};
