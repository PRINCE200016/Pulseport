import React from 'react';
import { Card, Typography, Row, Col, Progress, Button, Avatar, Space } from 'antd';
import { FireOutlined, SmileOutlined, UserOutlined, RobotOutlined } from '@ant-design/icons';
import { useNavigate } from 'react-router-dom';
import { useAuthStore } from '../../store/authStore';

const { Title, Paragraph, Text } = Typography;

export const MemberHomePage: React.FC = () => {
  const { user } = useAuthStore();
  const navigate = useNavigate();

  return (
    <Space direction="vertical" size="middle" style={{ width: '100%' }}>
      <Card variant="borderless" style={{ background: 'linear-gradient(135deg, #1677ff 0%, #0958d9 100%)', color: '#fff' }}>
        <Title level={3} style={{ color: '#fff', margin: 0 }}>
          Namaste, {user?.fullName || 'Fitness Champ'}!
        </Title>
        <Paragraph style={{ color: 'rgba(255,255,255,0.85)', margin: '4px 0 16px 0' }}>
          🔥 5-day streak! Keep up the momentum today.
        </Paragraph>
        <Button type="default" onClick={() => navigate('/app/log')}>
          Quick Log Today
        </Button>
      </Card>

      <Card title="Today's Pulse" variant="borderless">
        <Row gutter={[16, 16]} justify="space-around" style={{ textAlign: 'center' }}>
          <Col span={8}>
            <Progress type="circle" percent={68} size={64} format={() => '5.4k'} />
            <div style={{ marginTop: 6, fontSize: 12 }}>Steps</div>
          </Col>
          <Col span={8}>
            <Progress type="circle" percent={85} size={64} strokeColor="#52c41a" format={() => '7h'} />
            <div style={{ marginTop: 6, fontSize: 12 }}>Sleep</div>
          </Col>
          <Col span={8}>
            <Progress type="circle" percent={50} size={64} strokeColor="#faad14" format={() => '4/8'} />
            <div style={{ marginTop: 6, fontSize: 12 }}>Water</div>
          </Col>
        </Row>
      </Card>

      <Card title="Pulse Buddy Message" variant="borderless" extra={<RobotOutlined />}>
        <Paragraph style={{ fontStyle: 'italic', margin: 0 }}>
          "Great work! Finish a cardio session at the gym today and your streak reaches 6 days."
        </Paragraph>
      </Card>
    </Space>
  );
};

export const MemberLogPage: React.FC = () => {
  return (
    <Card title="Quick Log (Under 30s)" variant="borderless">
      <Paragraph>Logging controls for steps, sleep, water, workouts, and weight will be implemented in Phase 1 & 2.</Paragraph>
    </Card>
  );
};

export const MemberBuddyPage: React.FC = () => {
  return (
    <Card title="Pulse Buddy Chat" variant="borderless">
      <Paragraph>Conversational logging and AI companion chat will be enabled in Phase 2.</Paragraph>
    </Card>
  );
};

export const MemberProgressPage: React.FC = () => {
  return (
    <Card title="Progress & Badges" variant="borderless">
      <Paragraph>Progress analytics charts, weekly recaps, and badges will be available in Phase 2.</Paragraph>
    </Card>
  );
};

export const MemberProfilePage: React.FC = () => {
  const { user, logout } = useAuthStore();
  const navigate = useNavigate();

  return (
    <Card title="My Profile" variant="borderless">
      <Space direction="vertical" size="middle" style={{ width: '100%' }}>
        <Space>
          <Avatar size={64} icon={<UserOutlined />} />
          <div>
            <Title level={4} style={{ margin: 0 }}>{user?.fullName}</Title>
            <Text type="secondary">{user?.email}</Text>
          </div>
        </Space>
        <Button danger block onClick={() => { logout(); navigate('/login'); }}>
          Log Out
        </Button>
      </Space>
    </Card>
  );
};
