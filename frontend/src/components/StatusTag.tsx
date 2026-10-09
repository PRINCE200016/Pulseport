import React from 'react';
import { Tag } from 'antd';

interface StatusTagProps {
  status: string;
}

export const StatusTag: React.FC<StatusTagProps> = ({ status }) => {
  const getTagColor = (st: string) => {
    switch (st?.toUpperCase()) {
      case 'ACTIVE':
        return 'success';
      case 'PENDING':
        return 'warning';
      case 'GRACE':
        return 'gold';
      case 'ON_HOLD':
        return 'orange';
      case 'BLOCKED':
      case 'REJECTED':
      case 'CANCELLED':
      case 'DELETED':
        return 'error';
      case 'DELETION_SCHEDULED':
        return 'volcano';
      case 'INACTIVE':
      case 'EXPIRED':
        return 'default';
      default:
        return 'blue';
    }
  };

  return <Tag color={getTagColor(status)}>{status}</Tag>;
};
