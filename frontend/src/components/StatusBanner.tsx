import { useEffect, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { InfoCircleOutlined, WarningOutlined } from '@ant-design/icons';

interface StatusBannerProps {
  tone: 'warning' | 'info';
  children: ReactNode;
}

/** Full-width banner at the top of the content (Design.md 7.1). The Grace banner is not dismissible. */
export const StatusBanner = ({ tone, children }: StatusBannerProps) => (
  <div className={`pp-banner pp-banner--${tone}`} role="status">
    {tone === 'warning' ? <WarningOutlined aria-hidden="true" /> : <InfoCircleOutlined aria-hidden="true" />}
    <span>{children}</span>
  </div>
);

/** "You're offline…" while the browser has no connection (Design.md 6.5, 9). */
export const OfflineBar = () => {
  const { t } = useTranslation();
  const [online, setOnline] = useState(() => navigator.onLine);
  useEffect(() => {
    const update = () => setOnline(navigator.onLine);
    window.addEventListener('online', update);
    window.addEventListener('offline', update);
    return () => {
      window.removeEventListener('online', update);
      window.removeEventListener('offline', update);
    };
  }, []);
  return online ? null : <StatusBanner tone="info">{t('system.offline')}</StatusBanner>;
};
