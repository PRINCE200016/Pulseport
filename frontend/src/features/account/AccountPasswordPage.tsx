import { useTranslation } from 'react-i18next';
import { PageHeader } from '../../components/ui/Page';
import { ChangePasswordForm } from '../public/ChangePasswordForm';
import './account-screens.css';

/** `/{area}/account/password`: the voluntary change inside the role shell (Design.md 8.1, 8.6). */
export const AccountPasswordPage = () => {
  const { t } = useTranslation();
  return (
    <div className="pp-page pp-account-password">
      <PageHeader title={t('account2.password.title')} />
      <ChangePasswordForm />
    </div>
  );
};
