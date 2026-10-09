import React, { useState } from 'react';
import { Card, Form, Input, Button, Typography, Alert, message } from 'antd';
import { UserOutlined, LockOutlined } from '@ant-design/icons';
import { useNavigate, Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuthStore, UserRole } from '../../store/authStore';

const { Title } = Typography;

export const LoginPage: React.FC = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { setAuth } = useAuthStore();
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const onFinish = (values: { identifier: string; password: string }) => {
    setLoading(true);
    setErrorMsg(null);

    // Skeleton stub login: in Phase 0 / Milestone 0.2
    // If identifier contains 'admin', logs in as PLATFORM_ADMIN
    // If 'owner', logs in as GYM_OWNER
    // If 'branch', logs in as BRANCH_ADMIN
    // Else MEMBER
    setTimeout(() => {
      setLoading(false);
      let role: UserRole = 'MEMBER';
      let dest = '/app/home';

      if (values.identifier.includes('admin')) {
        role = 'PLATFORM_ADMIN';
        dest = '/platform/dashboard';
      } else if (values.identifier.includes('owner')) {
        role = 'GYM_OWNER';
        dest = '/owner/dashboard';
      } else if (values.identifier.includes('branch')) {
        role = 'BRANCH_ADMIN';
        dest = '/branch/dashboard';
      }

      setAuth(
        {
          id: 1,
          role,
          email: values.identifier,
          fullName: 'Demo User',
        },
        'mock_jwt_token'
      );
      message.success('Logged in successfully');
      navigate(dest);
    }, 600);
  };

  return (
    <div style={{ maxWidth: 400, margin: '40px auto', width: '100%' }}>
      <Card variant="borderless" style={{ boxShadow: '0 4px 12px rgba(0,0,0,0.08)' }}>
        <div style={{ textAlign: 'center', marginBottom: 24 }}>
          <Title level={3} style={{ margin: 0 }}>
            {t('auth.login')}
          </Title>
        </div>

        {errorMsg && <Alert message={errorMsg} type="error" showIcon style={{ marginBottom: 16 }} />}

        <Form layout="vertical" onFinish={onFinish}>
          <Form.Item
            name="identifier"
            label={t('auth.emailOrPhone')}
            rules={[{ required: true, message: 'Please input your email or phone' }]}
          >
            <Input prefix={<UserOutlined />} placeholder="admin@pulseport.com" />
          </Form.Item>

          <Form.Item
            name="password"
            label={t('auth.password')}
            rules={[{ required: true, message: 'Please input your password' }]}
          >
            <Input.Password prefix={<LockOutlined />} placeholder="••••••••" />
          </Form.Item>

          <Form.Item>
            <Button type="primary" htmlType="submit" block loading={loading} size="large">
              {t('auth.login')}
            </Button>
          </Form.Item>

          <div style={{ textAlign: 'center' }}>
            <Link to="/forgot-password">{t('auth.forgotPassword')}</Link>
          </div>
        </Form>
      </Card>
    </div>
  );
};
