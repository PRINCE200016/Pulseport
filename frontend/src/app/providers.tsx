import { useEffect, type ReactNode } from 'react';
import { QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp, ConfigProvider } from 'antd';
import { queryClient } from './queryClient';
import { applyModeToDocument, getAntdTheme, useThemeStore } from './theme';
import { setToaster } from './navigation';
import { MotionProvider } from '../components/motion/motion';
import '../i18n/i18n';

/** Hands AntD's themed message API to non-React code (the API client). */
const ToastBridge = () => {
  const { message } = AntdApp.useApp();
  useEffect(() => {
    setToaster({
      // Errors stay 5 s, success 2.5 s (Design.md 9)
      error: (text) => void message.error(text, 5),
      success: (text) => void message.success(text, 2.5),
      info: (text) => void message.info(text, 4),
    });
  }, [message]);
  return null;
};

export const AppProviders = ({ children }: { children: ReactNode }) => {
  const mode = useThemeStore((s) => s.mode);
  const syncSystem = useThemeStore((s) => s.syncSystem);

  useEffect(() => applyModeToDocument(mode), [mode]);

  // Theme "System" follows the OS setting live
  useEffect(() => {
    const query = window.matchMedia('(prefers-color-scheme: dark)');
    query.addEventListener?.('change', syncSystem);
    return () => query.removeEventListener?.('change', syncSystem);
  }, [syncSystem]);

  return (
    <QueryClientProvider client={queryClient}>
      <ConfigProvider theme={getAntdTheme(mode)}>
        <AntdApp>
          <ToastBridge />
          <MotionProvider>{children}</MotionProvider>
        </AntdApp>
      </ConfigProvider>
    </QueryClientProvider>
  );
};
