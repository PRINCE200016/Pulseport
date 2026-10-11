import { Segmented } from 'antd';
import { useTranslation } from 'react-i18next';
import { useThemeStore, type ThemeChoice } from '../app/theme';

/** EN / हिं (Design.md 7.1). Staff language is stored on this device only (section 14, G1). */
export const LanguageSwitch = () => {
  const { t, i18n } = useTranslation();
  const value = i18n.resolvedLanguage === 'hi' ? 'hi' : 'en';
  return (
    <Segmented
      aria-label={t('account.language')}
      value={value}
      onChange={(lang) => void i18n.changeLanguage(String(lang))}
      options={[
        { value: 'en', label: 'EN' },
        { value: 'hi', label: <span lang="hi">हिं</span> },
      ]}
    />
  );
};

export const ThemeSwitch = () => {
  const { t } = useTranslation();
  const { choice, setChoice } = useThemeStore();
  return (
    <Segmented
      aria-label={t('account.theme')}
      value={choice}
      onChange={(value) => setChoice(value as ThemeChoice)}
      options={[
        { value: 'system', label: t('account.themeSystem') },
        { value: 'light', label: t('account.themeLight') },
        { value: 'dark', label: t('account.themeDark') },
      ]}
    />
  );
};
