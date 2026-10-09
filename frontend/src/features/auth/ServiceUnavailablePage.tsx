import React from 'react';
import { Result, Button } from 'antd';
import { StopOutlined } from '@ant-design/icons';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';

export const ServiceUnavailablePage: React.FC = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();

  return (
    <div style={{ maxWidth: 500, margin: '60px auto', textAlign: 'center' }}>
      <Result
        icon={<StopOutlined style={{ color: '#ff4d4f' }} />}
        title={t('auth.serviceUnavailable')}
        subTitle={t('auth.serviceUnavailableMessage')}
        extra={[
          <Button type="primary" key="home" onClick={() => navigate('/')}>
            {t('common.back')}
          </Button>,
        ]}
      />
    </div>
  );
};
