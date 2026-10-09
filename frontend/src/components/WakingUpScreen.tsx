import React, { useEffect, useState } from 'react';
import { Spin, Button, Result } from 'antd';
import { useTranslation } from 'react-i18next';
import { apiClient } from '../api/axios';

interface WakingUpScreenProps {
  children: React.ReactNode;
}

export const WakingUpScreen: React.FC<WakingUpScreenProps> = ({ children }) => {
  const { t } = useTranslation();
  const [isServerReady, setIsServerReady] = useState<boolean>(false);
  const [showWakingUp, setShowWakingUp] = useState<boolean>(false);
  const [errorCount, setErrorCount] = useState<number>(0);

  useEffect(() => {
    let isMounted = true;
    let timer: NodeJS.Timeout | null = null;

    // Show waking up message if health check takes longer than 3 seconds
    timer = setTimeout(() => {
      if (isMounted && !isServerReady) {
        setShowWakingUp(true);
      }
    }, 3000);

    const pingHealth = async (delay = 0) => {
      if (delay > 0) {
        await new Promise((res) => setTimeout(res, delay));
      }
      try {
        const res = await apiClient.get('/health', { timeout: 4000 });
        if (res.data?.status === 'UP' || res.status === 200) {
          if (isMounted) {
            setIsServerReady(true);
            setShowWakingUp(false);
          }
          return;
        }
      } catch {
        if (isMounted) {
          setErrorCount((prev) => prev + 1);
          // Exponential backoff retry: 1s, 2s, 4s, capped at 5s
          const nextDelay = Math.min(1000 * Math.pow(1.5, errorCount), 5000);
          pingHealth(nextDelay);
        }
      }
    };

    pingHealth();

    return () => {
      isMounted = false;
      if (timer) clearTimeout(timer);
    };
  }, [errorCount, isServerReady]);

  if (!isServerReady && showWakingUp) {
    return (
      <div
        style={{
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          justifyContent: 'center',
          minHeight: '100vh',
          padding: '24px',
          textAlign: 'center',
          background: 'var(--bg-color, #f5f5f5)',
        }}
      >
        <Result
          icon={<Spin size="large" />}
          title={t('common.wakingUp')}
          subTitle="Free hosting services spin down on idle. Please hold on while we start the instance."
          extra={[
            <Button
              key="retry"
              type="primary"
              onClick={() => {
                setErrorCount(0);
                setShowWakingUp(true);
              }}
            >
              {t('common.retry')}
            </Button>,
          ]}
        />
      </div>
    );
  }

  return <>{children}</>;
};
