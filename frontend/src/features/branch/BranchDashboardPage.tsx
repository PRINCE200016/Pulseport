import React from 'react';
import { Row, Col } from 'antd';
import { PageHeader } from '../../components/PageHeader';
import { StatCard } from '../../components/StatCard';
import { TeamOutlined, UserAddOutlined, AlertOutlined } from '@ant-design/icons';

export const BranchDashboardPage: React.FC = () => {
  return (
    <div>
      <PageHeader title="Branch Operations" subtitle="Branch check-ins, approvals, and renewals" />
      <Row gutter={[16, 16]}>
        <Col xs={24} sm={8}>
          <StatCard title="Branch Members" value={118} prefix={<TeamOutlined />} />
        </Col>
        <Col xs={24} sm={8}>
          <StatCard title="Pending Approvals" value={2} prefix={<UserAddOutlined />} />
        </Col>
        <Col xs={24} sm={8}>
          <StatCard title="Inactive Members (7d)" value={9} prefix={<AlertOutlined />} />
        </Col>
      </Row>
    </div>
  );
};
