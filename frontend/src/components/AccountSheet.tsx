import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { KeyOutlined, LogoutOutlined, QuestionCircleOutlined } from '@ant-design/icons';
import { Sheet } from './Sheet';
import { LanguageSwitch, ThemeSwitch } from './PreferenceSwitches';
import { useAuthStore, homeFor } from '../store/authStore';
import { logout } from '../api/session';
import { resetGuide } from './guide/FirstUseGuide';
import { PushRow } from './PushRow';
import './account.css';

interface AccountSheetProps {
  open: boolean;
  onClose: () => void;
}

export const initials = (name?: string | null) =>
  (name ?? '')
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]!.toUpperCase())
    .join('') || '?';

/** Avatar menu (Design.md 7.1, 8.6): who you are, language, theme, password, log out. */
export const AccountSheet = ({ open, onClose }: AccountSheetProps) => {
  const { t } = useTranslation();
  const user = useAuthStore((s) => s.user);
  const navigate = useNavigate();
  if (!user) return null;
  const passwordRoute = user.role === 'MEMBER' ? '/app/me/password' : `${homeFor(user.role)}/account/password`;
  const guideRole = user.role === 'GYM_OWNER' || user.role === 'BRANCH_ADMIN' || user.role === 'MEMBER' ? user.role : null;

  return (
    <Sheet open={open} onClose={onClose} title={t('account.title')}>
      <div className="pp-account">
        <span className="pp-avatar pp-account__avatar" aria-hidden="true">
          {initials(user.fullName)}
        </span>
        <div className="pp-account__who">
          <strong className="pp-account__name">{user.fullName}</strong>
          <span className="pp-account__meta">
            {t(`roles.${user.role}`)}
            {user.userCode ? ` · ${user.userCode}` : ''}
          </span>
          {user.email && <span className="pp-account__meta">{user.email}</span>}
        </div>
      </div>

      <div className="pp-account__prefs">
        <div className="pp-account__pref">
          <span>{t('account.language')}</span>
          <LanguageSwitch />
        </div>
        <div className="pp-account__pref">
          <span>{t('account.theme')}</span>
          <ThemeSwitch />
        </div>
        {/* Members turn them on from Me › App permissions (the setup screen) */}
        {(user.role === 'GYM_OWNER' || user.role === 'BRANCH_ADMIN') && <PushRow />}
      </div>

      <div className="pp-sheet-divider" />
      <ul className="pp-sheet-list">
        <li>
          {guideRole && (
            <button
              type="button"
              className="pp-sheet-row"
              onClick={() => {
                onClose();
                navigate(homeFor(guideRole));
                resetGuide(guideRole);
              }}
            >
              <QuestionCircleOutlined aria-hidden="true" />
              {t('guide.again')}
            </button>
          )}
          <Link to={passwordRoute} className="pp-sheet-row" onClick={onClose}>
            <KeyOutlined aria-hidden="true" />
            {t('account.changePassword')}
          </Link>
        </li>
        <li>
          <button type="button" className="pp-sheet-row pp-sheet-row--danger" onClick={() => void logout()}>
            <LogoutOutlined aria-hidden="true" />
            {t('account.logout')}
          </button>
        </li>
      </ul>
    </Sheet>
  );
};
