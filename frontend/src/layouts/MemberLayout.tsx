import React from 'react';
import { Outlet, useNavigate, useLocation } from 'react-router-dom';
import { Layout, Alert } from 'antd';
import {
  HomeOutlined,
  FormOutlined,
  RobotOutlined,
  LineChartOutlined,
  UserOutlined,
} from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { useAuthStore } from '../store/authStore';

const { Content, Footer } = Layout;

export const MemberLayout: React.FC = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const { gymStatus } = useAuthStore();

  const tabs = [
    { key: '/app/home', icon: <HomeOutlined />, label: t('nav.home') },
    { key: '/app/log', icon: <FormOutlined />, label: t('nav.log') },
    { key: '/app/buddy', icon: <RobotOutlined />, label: t('nav.buddy') },
    { key: '/app/progress', icon: <LineChartOutlined />, label: t('nav.progress') },
    { key: '/app/profile', icon: <UserOutlined />, label: t('nav.profile') },
  ];

  return (
    <Layout style={{ minHeight: '100vh', paddingBottom: 64 }}>
      {gymStatus === 'GRACE' && (
        <Alert
          type="warning"
          message={t('status.graceWarning')}
          banner
          closable
        />
      )}

      <Content style={{ padding: '16px', maxWidth: 600, margin: '0 auto', width: '100%' }}>
        <Outlet />
      </Content>

      {/* Mobile-first bottom navigation bar */}
      <Footer
        style={{
          position: 'fixed',
          bottom: 0,
          left: 0,
          right: 0,
          height: 60,
          padding: '0 8px',
          display: 'flex',
          justifyContent: 'space-around',
          alignItems: 'center',
          background: 'inherit',
          borderTop: '1px solid rgba(0,0,0,0.08)',
          zIndex: 1000,
          backdropFilter: 'blur(8px)',
        }}
      >
        {tabs.map((tab) => {
          const isActive = location.pathname.startsWith(tab.key);
          return (
            <div
              key={tab.key}
              onClick={() => navigate(tab.key)}
              style={{
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'center',
                justifyContent: 'center',
                cursor: 'pointer',
                color: isActive ? '#1677ff' : '#8c8c8c',
                fontSize: 11,
                gap: 2,
                flex: 1,
              }}
            >
              <div style={{ fontSize: 18 }}>{tab.icon}</div>
              <span>{tab.label}</span>
            </div>
          );
        })}
      </Footer>
    </Layout>
  );
};
