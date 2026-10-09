import React from 'react';
import { Result, Button } from 'antd';
import { ClockCircleOutlined } from '@ant-design/icons';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';

export const ApprovalPendingPage: React.FC = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();

  return (
    <div style={{ maxWidth: 500, margin: '60px auto', textAlign: 'center' }}>
      <Result
        icon={<ClockCircleOutlined style={{ color: '#faad14' }} />}
        title={t('auth.approvalPending')}
        subTitle={t('auth.approvalPendingMessage')}
        extra={[
          <Button type="primary" key="home" onClick={() => navigate('/')}>
            {t('common.back')}
          </Button>,
        ]}
      />
    </div>
  );
};
