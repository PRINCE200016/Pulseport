import React from 'react';
import { Card, Typography, Button } from 'antd';
import { useNavigate } from 'react-router-dom';

const { Title, Paragraph } = Typography;

export const ForgotPasswordPage: React.FC = () => {
  const navigate = useNavigate();
  return (
    <div style={{ maxWidth: 400, margin: '40px auto' }}>
      <Card title="Reset Password" variant="borderless">
        <Paragraph>Password recovery using email OTP will be available in Phase 1.</Paragraph>
        <Button onClick={() => navigate('/login')}>Back to Login</Button>
      </Card>
    </div>
  );
};
