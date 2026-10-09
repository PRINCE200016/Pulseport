import React from 'react';
import { Row, Col, Card } from 'antd';
import { PageHeader } from '../../components/PageHeader';
import { StatCard } from '../../components/StatCard';
import { ShopOutlined, CheckCircleOutlined, DollarOutlined, RobotOutlined } from '@ant-design/icons';

export const PlatformDashboardPage: React.FC = () => {
  return (
    <div>
      <PageHeader
        title="Platform Overview"
        subtitle="Global platform management and subscriptions overview"
      />

      <Row gutter={[16, 16]}>
        <Col xs={24} sm={12} lg={6}>
          <StatCard title="Active Gyms" value={12} prefix={<ShopOutlined />} />
        </Col>
        <Col xs={24} sm={12} lg={6}>
          <StatCard title="Pending Approvals" value={3} prefix={<CheckCircleOutlined />} />
        </Col>
        <Col xs={24} sm={12} lg={6}>
          <StatCard title="Monthly Revenue" value="₹48,000" prefix={<DollarOutlined />} />
        </Col>
        <Col xs={24} sm={12} lg={6}>
          <StatCard title="AI Messages (Today)" value={142} prefix={<RobotOutlined />} />
        </Col>
      </Row>

      <Card style={{ marginTop: 24 }} title="Platform Activity">
        System initialized and operational on Spring Boot + Neon PostgreSQL.
      </Card>
    </div>
  );
};
