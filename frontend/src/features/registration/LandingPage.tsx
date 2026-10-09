import React from 'react';
import { Card, Button, Typography, Space, Row, Col } from 'antd';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';

const { Title, Paragraph } = Typography;

export const LandingPage: React.FC = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();

  return (
    <div style={{ maxWidth: 1000, margin: '40px auto', padding: '0 16px', textAlign: 'center' }}>
      <Title level={1} style={{ fontSize: '2.5rem', marginBottom: 16 }}>
        PulsePort
      </Title>
      <Paragraph style={{ fontSize: '1.25rem', color: '#595959', marginBottom: 32 }}>
        {t('common.tagline')}
      </Paragraph>

      <Space size="middle" style={{ marginBottom: 48 }}>
        <Button type="primary" size="large" onClick={() => navigate('/login')}>
          {t('auth.login')}
        </Button>
      </Space>

      <Row gutter={[24, 24]}>
        <Col xs={24} md={8}>
          <Card title="Multi-Gym & Multi-Branch" variant="borderless">
            Manage single or multi-branch gym networks effortlessly with role-based isolation.
          </Card>
        </Col>
        <Col xs={24} md={8}>
          <Card title="Frictionless QR Onboarding" variant="borderless">
            Instant member registration via branch QR posters with administrator approval workflow.
          </Card>
        </Col>
        <Col xs={24} md={8}>
          <Card title="Pulse Buddy AI Companion" variant="borderless">
            Empower members with natural language logging and friendly motivation in Hinglish, Hindi, or English.
          </Card>
        </Col>
      </Row>
    </div>
  );
};
