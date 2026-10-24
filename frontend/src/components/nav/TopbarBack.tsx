import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeftOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';

/** React Router keeps the position in its history entries; above 0 there is a screen to go back to. */
const canGoBack = () => ((window.history.state as { idx?: number } | null)?.idx ?? 0) > 0;

/**
 * The top-bar back arrow on every screen that is not a tab (D63): to the page's own `to` when it
 * gives one, else back where the user came from, else the area home (e.g. after opening a link).
 */
export const TopbarBack = ({ to, home }: { to?: string | null; home: string }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  if (to) {
    return (
      <Link to={to} className="pp-icon-btn pp-pressable pp-topbar__back" aria-label={t('nav.back')}>
        <ArrowLeftOutlined />
      </Link>
    );
  }
  return (
    <button
      type="button"
      className="pp-icon-btn pp-pressable pp-topbar__back"
      aria-label={t('nav.back')}
      onClick={() => (canGoBack() ? navigate(-1) : navigate(home))}
    >
      <ArrowLeftOutlined />
    </button>
  );
};
