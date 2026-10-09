import React from 'react';
import { Card, Typography } from 'antd';
import { useParams } from 'react-router-dom';

const { Title, Paragraph } = Typography;

export const GymRegistrationPage: React.FC = () => {
  const { token } = useParams<{ token: string }>();

  return (
    <div style={{ maxWidth: 600, margin: '40px auto' }}>
      <Card title="Register Your Gym" variant="borderless">
        <Paragraph>Registering gym with platform QR token: <strong>{token}</strong></Paragraph>
        <Paragraph type="secondary">Gym onboarding form will be available in Phase 1.</Paragraph>
      </Card>
    </div>
  );
};

export const MemberRegistrationPage: React.FC = () => {
  const { branchQrToken } = useParams<{ branchQrToken: string }>();

  return (
    <div style={{ maxWidth: 600, margin: '40px auto' }}>
      <Card title="Join Gym Branch" variant="borderless">
        <Paragraph>Joining branch via QR token: <strong>{branchQrToken}</strong></Paragraph>
        <Paragraph type="secondary">Member registration form with health consent will be available in Phase 1.</Paragraph>
      </Card>
    </div>
  );
};
