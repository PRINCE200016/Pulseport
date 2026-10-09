import React from 'react';
import { Result, Button } from 'antd';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';

export const AccessDeniedPage: React.FC = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();

  return (
    <div style={{ maxWidth: 500, margin: '60px auto', textAlign: 'center' }}>
      <Result
        status="403"
        title={t('auth.accessDenied')}
        subTitle={t('auth.accessDeniedMessage')}
        extra={[
          <Button type="primary" key="home" onClick={() => navigate('/login')}>
            {t('auth.login')}
          </Button>,
        ]}
      />
    </div>
  );
};
