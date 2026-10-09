import React from 'react';
import { QueryClientProvider } from '@tanstack/react-query';
import { ConfigProvider, App as AntdApp } from 'antd';
import { queryClient } from './queryClient';
import { useThemeStore, getAntdTheme } from './theme';
import { WakingUpScreen } from '../components/WakingUpScreen';
import '../i18n/i18n';

interface AppProvidersProps {
  children: React.ReactNode;
}

export const AppProviders: React.FC<AppProvidersProps> = ({ children }) => {
  const { mode } = useThemeStore();

  return (
    <QueryClientProvider client={queryClient}>
      <ConfigProvider theme={getAntdTheme(mode)}>
        <AntdApp>
          <WakingUpScreen>{children}</WakingUpScreen>
        </AntdApp>
      </ConfigProvider>
    </QueryClientProvider>
  );
};
