import React from 'react';
import { Row, Col, Card } from 'antd';
import { PageHeader } from '../../components/PageHeader';
import { StatCard } from '../../components/StatCard';
import { TeamOutlined, BranchesOutlined, CheckCircleOutlined } from '@ant-design/icons';

export const OwnerDashboardPage: React.FC = () => {
  return (
    <div>
      <PageHeader title="Gym Overview" subtitle="Branches and member statistics" />
      <Row gutter={[16, 16]}>
        <Col xs={24} sm={8}>
          <StatCard title="Active Members" value={245} prefix={<TeamOutlined />} />
        </Col>
        <Col xs={24} sm={8}>
          <StatCard title="Active Branches" value={2} prefix={<BranchesOutlined />} />
        </Col>
        <Col xs={24} sm={8}>
          <StatCard title="Renewals Due (7d)" value={14} prefix={<CheckCircleOutlined />} />
        </Col>
      </Row>
    </div>
  );
};

export const OwnerSubscriptionPage: React.FC = () => {
  return (
    <div>
      <PageHeader title="My Subscription" subtitle="Plan tier, validity, and limits" />
      <Card title="Current Subscription">
        <p><strong>Plan:</strong> Pro Multi-Branch</p>
        <p><strong>Status:</strong> Active</p>
        <p><strong>Branch Limit:</strong> 2 of 3 used</p>
        <p><strong>AI Buddy:</strong> Enabled</p>
      </Card>
    </div>
  );
};
