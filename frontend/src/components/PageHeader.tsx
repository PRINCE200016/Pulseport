import React from 'react';
import { Typography, Space } from 'antd';

const { Title, Paragraph } = Typography;

interface PageHeaderProps {
  title: string;
  subtitle?: string;
  extra?: React.ReactNode;
}

export const PageHeader: React.FC<PageHeaderProps> = ({ title, subtitle, extra }) => {
  return (
    <div
      style={{
        display: 'flex',
        justifyContent: 'space-between',
        alignItems: 'flex-start',
        marginBottom: 24,
        flexWrap: 'wrap',
        gap: 16,
      }}
    >
      <div>
        <Title level={3} style={{ margin: 0 }}>
          {title}
        </Title>
        {subtitle && (
          <Paragraph type="secondary" style={{ margin: '4px 0 0 0' }}>
            {subtitle}
          </Paragraph>
        )}
      </div>
      {extra && <Space>{extra}</Space>}
    </div>
  );
};
