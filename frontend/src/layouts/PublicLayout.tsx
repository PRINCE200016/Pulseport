import React from 'react';
import { Outlet, useNavigate } from 'react-router-dom';
import { Layout, Button, Space, Typography, Dropdown, MenuProps } from 'antd';
import { GlobalOutlined, SunOutlined, MoonOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { useThemeStore } from '../app/theme';

const { Header, Content, Footer } = Layout;
const { Title, Text } = Typography;

export const PublicLayout: React.FC = () => {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const { mode, toggleTheme } = useThemeStore();

  const languageItems: MenuProps['items'] = [
    { key: 'en', label: 'English', onClick: () => i18n.changeLanguage('en') },
    { key: 'hi', label: 'हिंदी (Hindi)', onClick: () => i18n.changeLanguage('hi') },
  ];

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Header
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          padding: '0 20px',
          background: 'inherit',
          borderBottom: '1px solid rgba(0,0,0,0.06)',
        }}
      >
        <div
          style={{ cursor: 'pointer', display: 'flex', alignItems: 'center', gap: 8 }}
          onClick={() => navigate('/')}
        >
          <div
            style={{
              width: 32,
              height: 32,
              borderRadius: 8,
              background: '#1677ff',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              color: '#fff',
              fontWeight: 'bold',
            }}
          >
            P
          </div>
          <Title level={4} style={{ margin: 0, color: '#1677ff' }}>
            PulsePort
          </Title>
        </div>

        <Space>
          <Dropdown menu={{ items: languageItems }} trigger={['click']}>
            <Button icon={<GlobalOutlined />}>
              {i18n.language === 'hi' ? 'हिंदी' : 'EN'}
            </Button>
          </Dropdown>
          <Button
            icon={mode === 'dark' ? <SunOutlined /> : <MoonOutlined />}
            onClick={toggleTheme}
          />
        </Space>
      </Header>

      <Content style={{ padding: '24px 16px', display: 'flex', flexDirection: 'column' }}>
        <Outlet />
      </Content>

      <Footer style={{ textAlign: 'center', padding: '16px' }}>
        <Text type="secondary">PulsePort © 2026 – {t('common.tagline')}</Text>
      </Footer>
    </Layout>
  );
};
