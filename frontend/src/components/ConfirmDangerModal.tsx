import React, { useState } from 'react';
import { Modal, Input, Typography, Alert } from 'antd';

const { Text, Paragraph } = Typography;

interface ConfirmDangerModalProps {
  open: boolean;
  title: string;
  description: string;
  requiredConfirmationText?: string;
  onConfirm: () => void;
  onCancel: () => void;
  confirmLoading?: boolean;
}

export const ConfirmDangerModal: React.FC<ConfirmDangerModalProps> = ({
  open,
  title,
  description,
  requiredConfirmationText,
  onConfirm,
  onCancel,
  confirmLoading = false,
}) => {
  const [inputText, setInputText] = useState('');

  const isConfirmed = requiredConfirmationText
    ? inputText.trim() === requiredConfirmationText.trim()
    : true;

  const handleOk = () => {
    if (isConfirmed) {
      onConfirm();
      setInputText('');
    }
  };

  const handleCancel = () => {
    setInputText('');
    onCancel();
  };

  return (
    <Modal
      open={open}
      title={title}
      okText="Confirm & Proceed"
      okButtonProps={{ danger: true, disabled: !isConfirmed, loading: confirmLoading }}
      onOk={handleOk}
      onCancel={handleCancel}
      destroyOnClose
    >
      <Alert
        type="error"
        showIcon
        message={description}
        style={{ marginBottom: 16 }}
      />
      {requiredConfirmationText && (
        <div>
          <Paragraph>
            To confirm this action, please type <Text strong copyable>{requiredConfirmationText}</Text> below:
          </Paragraph>
          <Input
            value={inputText}
            onChange={(e) => setInputText(e.target.value)}
            placeholder={`Type ${requiredConfirmationText} to confirm`}
          />
        </div>
      )}
    </Modal>
  );
};
