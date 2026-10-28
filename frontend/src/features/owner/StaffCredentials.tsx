import { App, Button, Modal } from 'antd';
import { CopyOutlined, ShareAltOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import type { BranchAdmin } from './api';

/**
 * Staff ID and the temporary password, shown once after creating a Branch Admin or resetting the
 * password (D80). The password is never shown again, so it can be copied or shared from here.
 */
export const StaffCredentials = ({ admin, onClose }: { admin: BranchAdmin | null; onClose: () => void }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  if (!admin) return null;
  const text = t('owner.admins.credentialsText', { name: admin.fullName, staffId: admin.staffCode, password: admin.temporaryPassword });
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(text);
      void message.success(t('owner.admins.copied'), 2);
    } catch {
      void message.error(t('owner.admins.copyFailed'), 4);
    }
  };
  return (
    <Modal
      open
      centered
      width={360}
      title={t('owner.admins.credentialsTitle')}
      onCancel={onClose}
      maskClosable={false}
      footer={
        <div className="pp-sheet-footer">
          {typeof navigator.share === 'function' && (
            <Button icon={<ShareAltOutlined />} onClick={() => void navigator.share({ text }).catch(() => undefined)}>
              {t('owner.admins.share')}
            </Button>
          )}
          <Button icon={<CopyOutlined />} onClick={() => void copy()}>
            {t('owner.admins.copy')}
          </Button>
          <Button type="primary" onClick={onClose}>
            {t('owner.admins.done')}
          </Button>
        </div>
      }
    >
      <p className="pp-muted">{t('owner.admins.credentialsOnce')}</p>
      <dl className="pp-credentials">
        <div>
          <dt>{t('owner.admins.staffId')}</dt>
          <dd className="pp-stat">{admin.staffCode ?? '—'}</dd>
        </div>
        <div>
          <dt>{t('owner.admins.tempPassword')}</dt>
          <dd className="pp-stat">{admin.temporaryPassword ?? '—'}</dd>
        </div>
      </dl>
    </Modal>
  );
};
