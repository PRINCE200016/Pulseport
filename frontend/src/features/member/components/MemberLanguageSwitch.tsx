import { Segmented } from 'antd';
import { useTranslation } from 'react-i18next';
import { toast } from '../../../app/navigation';
import { useSaveSettings } from '../api';
import '../member.css';

/** English / हिंदी, applied at once and saved to the account as uiLanguage (Design.md 8.5 Settings). */
export const MemberLanguageSwitch = ({ onSaved }: { onSaved?: () => void }) => {
  const { t, i18n } = useTranslation();
  const save = useSaveSettings();
  const value = i18n.resolvedLanguage === 'hi' ? 'hi' : 'en';
  return (
    <Segmented
      aria-label={t('member.settings.language')}
      value={value}
      onChange={(next) => {
        const lang = String(next);
        void i18n.changeLanguage(lang);
        save.mutate(
          { uiLanguage: lang },
          { onSuccess: () => onSaved?.(), onError: () => toast.error(t('member.settings.notSaved')) },
        );
      }}
      options={[
        { value: 'en', label: 'English' },
        { value: 'hi', label: <span lang="hi">हिंदी</span> },
      ]}
    />
  );
};
