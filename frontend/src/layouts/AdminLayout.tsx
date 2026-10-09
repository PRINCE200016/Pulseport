import React, { useState, useEffect } from 'react';
import { Outlet, useNavigate, useLocation } from 'react-router-dom';
import {
  Layout,
  Menu,
  Button,
  Space,
  Typography,
  Dropdown,
  MenuProps,
  Alert,
  Drawer,
  Tag,
} from 'antd';
import {
  DashboardOutlined,
  ShopOutlined,
  TeamOutlined,
  CreditCardOutlined,
  SettingOutlined,
  FileTextOutlined,
  LogoutOutlined,
  MenuOutlined,
  SunOutlined,
  MoonOutlined,
  GlobalOutlined,
  BranchesOutlined,
} from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { useAuthStore } from '../store/authStore';
import { useThemeStore } from '../app/theme';

const { Header, Sider, Content } = Layout;
const { Title, Text } = Typography;

export const AdminLayout: React.FC = () => {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const { user, gymStatus, logout } = useAuthStore();
  const { mode, toggleTheme } = useThemeStore();

  const [collapsed, setCollapsed] = useState(false);
  const [mobileDrawerOpen, setMobileDrawerOpen] = useState(false);
  const [isMobile, setIsMobile] = useState(window.innerWidth < 768);

  useEffect(() => {
    const handleResize = () => {
      setIsMobile(window.innerWidth < 768);
    };
    window.addEventListener('resize', handleResize);
    return () => window.removeEventListener('resize', handleResize);
  }, []);

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  const getMenuItems = (): MenuProps['items'] => {
    const role = user?.role;
    if (role === 'PLATFORM_ADMIN') {
      return [
        { key: '/platform/dashboard', icon: <DashboardOutlined />, label: t('nav.dashboard') },
        { key: '/platform/gyms', icon: <ShopOutlined />, label: t('nav.gyms') },
        { key: '/platform/plans', icon: <CreditCardOutlined />, label: t('nav.plans') },
        { key: '/platform/settings', icon: <SettingOutlined />, label: t('nav.settings') },
        { key: '/platform/audit', icon: <FileTextOutlined />, label: t('nav.auditLog') },
      ];
    }
    if (role === 'GYM_OWNER') {
      return [
        { key: '/owner/dashboard', icon: <DashboardOutlined />, label: t('nav.dashboard') },
        { key: '/owner/branches', icon: <BranchesOutlined />, label: t('nav.branches') },
        { key: '/owner/members', icon: <TeamOutlined />, label: t('nav.members') },
        { key: '/owner/plans', icon: <CreditCardOutlined />, label: t('nav.plans') },
        { key: '/owner/subscription', icon: <SettingOutlined />, label: 'My Subscription' },
        { key: '/owner/reports', icon: <FileTextOutlined />, label: t('nav.reports') },
      ];
    }
    // BRANCH_ADMIN
    return [
      { key: '/branch/dashboard', icon: <DashboardOutlined />, label: t('nav.dashboard') },
      { key: '/branch/members', icon: <TeamOutlined />, label: t('nav.members') },
      { key: '/branch/renewals', icon: <CreditCardOutlined />, label: 'Renewals' },
      { key: '/branch/announcements', icon: <FileTextOutlined />, label: 'Announcements' },
    ];
  };

  const handleMenuClick: MenuProps['onClick'] = ({ key }) => {
    navigate(key);
    if (isMobile) {
      setMobileDrawerOpen(false);
    }
  };

  const languageItems: MenuProps['items'] = [
    { key: 'en', label: 'English', onClick: () => i18n.changeLanguage('en') },
    { key: 'hi', label: 'हिंदी (Hindi)', onClick: () => i18n.changeLanguage('hi') },
  ];

  return (
    <Layout style={{ minHeight: '100vh' }}>
      {/* Persistent Grace Period warning banner */}
      {gymStatus === 'GRACE' && (
        <Alert
          type="warning"
          message={t('status.graceWarning')}
          banner
          closable
        />
      )}

      {/* Desktop Sidebar */}
      {!isMobile && (
        <Sider
          collapsible
          collapsed={collapsed}
          onCollapse={setCollapsed}
          theme={mode === 'dark' ? 'dark' : 'light'}
          style={{
            borderRight: '1px solid rgba(0,0,0,0.06)',
          }}
        >
          <div
            style={{
              height: 64,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              fontWeight: 'bold',
              color: '#1677ff',
              fontSize: 18,
            }}
          >
            {collapsed ? 'P' : 'PulsePort'}
          </div>
          <Menu
            mode="inline"
            selectedKeys={[location.pathname]}
            items={getMenuItems()}
            onClick={handleMenuClick}
          />
        </Sider>
      )}

      {/* Mobile Drawer Navigation */}
      {isMobile && (
        <Drawer
          title="PulsePort Menu"
          placement="left"
          onClose={() => setMobileDrawerOpen(false)}
          open={mobileDrawerOpen}
          bodyStyle={{ padding: 0 }}
        >
          <Menu
            mode="inline"
            selectedKeys={[location.pathname]}
            items={getMenuItems()}
            onClick={handleMenuClick}
          />
        </Drawer>
      )}

      <Layout>
        <Header
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            padding: '0 16px',
            background: 'inherit',
            borderBottom: '1px solid rgba(0,0,0,0.06)',
          }}
        >
          <Space>
            {isMobile && (
              <Button
                icon={<MenuOutlined />}
                onClick={() => setMobileDrawerOpen(true)}
              />
            )}
            <Title level={4} style={{ margin: 0 }}>
              {user?.role?.replace('_', ' ')}
            </Title>
            {user?.role && <Tag color="blue">{user.role}</Tag>}
          </Space>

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
            <Button icon={<LogoutOutlined />} onClick={handleLogout} danger>
              {!isMobile && t('common.logout')}
            </Button>
          </Space>
        </Header>

        <Content style={{ padding: '20px 16px', overflow: 'initial' }}>
          <Outlet />
        </Content>
      </Layout>
    </Layout>
  );
};
