import { Link } from 'react-router-dom';
import { CommentOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { PageHeader } from '../../../components/ui/Page';
import '../member.css';

/** Pulse Buddy is Phase 5: a calm coming-soon screen that keeps the tab in place (Design.md 8.5). */
export const BuddyPage = () => {
  const { t } = useTranslation();
  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.buddy.title')} />
      <div className="pp-buddy-soon">
        <span className="pp-buddy-soon__mark" aria-hidden="true">
          <CommentOutlined />
        </span>
        <p className="pp-buddy-soon__text">{t('member.buddy.body')}</p>
        <Link to="/app/log" className="pp-pulse-button pp-pressable">
          {t('member.home.logToday')}
        </Link>
      </div>
    </div>
  );
};

export default BuddyPage;
