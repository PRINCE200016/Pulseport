import React from 'react';
import { Card, Statistic } from 'antd';

interface StatCardProps {
  title: string;
  value: string | number;
  prefix?: React.ReactNode;
  suffix?: React.ReactNode;
  loading?: boolean;
}

export const StatCard: React.FC<StatCardProps> = ({ title, value, prefix, suffix, loading = false }) => {
  return (
    <Card loading={loading} variant="borderless" style={{ boxShadow: '0 2px 8px rgba(0,0,0,0.06)' }}>
      <Statistic title={title} value={value} prefix={prefix} suffix={suffix} />
    </Card>
  );
};
