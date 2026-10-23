import { useEffect, useState, type ReactNode } from 'react';
import { Input, Segmented, Switch } from 'antd';
import { CheckOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { toApiError } from '../../../api/errors';
import { toast } from '../../../app/navigation';
import { PageHeader, PageSkeleton, Section } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { ConfirmDangerModal } from '../../../components/ui/controls';
import { ThemeSwitch } from '../../../components/PreferenceSwitches';
import { AnimatePresence, m, motionTokens } from '../../../components/motion/motion';
import { useProfile, useSaveSettings, type MeProfileDto, type MySettingsRequest } from '../api';
import { MemberLanguageSwitch } from '../components/MemberLanguageSwitch';
import { PhoneSyncSection } from '../components/PhoneSync';
import '../member.css';

const Saved = ({ show }: { show: boolean }) => {
  const { t } = useTranslation();
  return (
    <span className="pp-inline-saved" role="status">
      <AnimatePresence>
        {show && (
          <m.span initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={motionTokens.fast}>
            <CheckOutlined aria-hidden="true" /> {t('member.settings.saved')}
          </m.span>
        )}
      </AnimatePresence>
    </span>
  );
};

const SettingRow = ({ label, hint, saved, children, htmlFor }: { label: string; hint?: string; saved?: boolean; children: ReactNode; htmlFor?: string }) => (
  <div className="pp-setting">
    <div className="pp-setting__head">
      <label className="pp-setting__label" htmlFor={htmlFor}>
        {label}
      </label>
      <Saved show={!!saved} />
    </div>
    {hint && <p className="pp-field__hint">{hint}</p>}
    {children}
  </div>
);

const SettingsForm = ({ profile }: { profile: MeProfileDto }) => {
  const { t } = useTranslation();
  const save = useSaveSettings();
  const [savedKey, setSavedKey] = useState<string | null>(null);
  const [confirmOff, setConfirmOff] = useState(false);
  const [buddyName, setBuddyName] = useState(profile.buddyName ?? '');
  const [nameError, setNameError] = useState<string>();

  useEffect(() => {
    if (!savedKey) return;
    const timer = window.setTimeout(() => setSavedKey(null), 2000);
    return () => window.clearTimeout(timer);
  }, [savedKey]);

  /** Each change saves on its own with a small inline "Saved" (Design.md 8.5 Settings). */
  const change = (key: string, body: MySettingsRequest, after?: () => void) =>
    save.mutate(body, {
      onSuccess: () => {
        setSavedKey(key);
        after?.();
      },
      onError: (error) => {
        const apiError = toApiError(error);
        const field = apiError.fieldErrors.find((f) => f.field === 'buddyName');
        if (field) setNameError(field.message);
        else toast.error(apiError.message ?? t('member.settings.notSaved'));
      },
    });

  const saveName = () => {
    const name = buddyName.trim();
    if (name === (profile.buddyName ?? '')) return;
    if (name.length < 1 || name.length > 30) return setNameError(t('member.settings.buddyNameLength'));
    setNameError(undefined);
    change('buddyName', { buddyName: name });
  };

  return (
    <>
      <Section>
        <SettingRow label={t('member.settings.language')} saved={savedKey === 'language'}>
          <MemberLanguageSwitch onSaved={() => setSavedKey('language')} />
        </SettingRow>
        <SettingRow label={t('account.theme')} hint={t('member.settings.themeHint')}>
          <ThemeSwitch />
        </SettingRow>
        <SettingRow label={t('member.settings.tracking')} hint={t('member.settings.trackingHint')} saved={savedKey === 'tracking'} htmlFor="pp-tracking">
          <Switch
            id="pp-tracking"
            checked={!!profile.healthDataConsent}
            loading={save.isPending && save.variables?.healthDataConsent !== undefined}
            onChange={(on) => (on ? change('tracking', { healthDataConsent: true }) : setConfirmOff(true))}
          />
        </SettingRow>
      </Section>

      <PhoneSyncSection consent={!!profile.healthDataConsent} />

      <Section title={t('member.settings.buddyGroup')} id="pp-buddy-settings">
        <SettingRow label={t('member.settings.buddyName')} saved={savedKey === 'buddyName'} htmlFor="pp-buddy-name">
          <Input
            id="pp-buddy-name"
            value={buddyName}
            maxLength={30}
            status={nameError ? 'error' : undefined}
            aria-invalid={!!nameError}
            aria-describedby={nameError ? 'pp-buddy-name-error' : undefined}
            onChange={(e) => setBuddyName(e.target.value)}
            onBlur={saveName}
            onPressEnter={saveName}
          />
          {nameError && (
            <span id="pp-buddy-name-error" className="pp-field__error" role="alert">
              {nameError}
            </span>
          )}
        </SettingRow>
        <SettingRow label={t('member.settings.buddyLanguage')} saved={savedKey === 'buddyLanguage'}>
          <Segmented
            block
            aria-label={t('member.settings.buddyLanguage')}
            value={profile.buddyLanguage === 'HINDI' ? 'HINDI' : 'ENGLISH'}
            onChange={(v) => change('buddyLanguage', { buddyLanguage: v as MySettingsRequest['buddyLanguage'] })}
            options={(['ENGLISH', 'HINDI'] as const).map((value) => ({ value, label: t(`member.settings.buddyLanguages.${value}`) }))}
          />
        </SettingRow>
        <SettingRow label={t('member.settings.aiConsent')} hint={t('member.settings.aiConsentHint')} saved={savedKey === 'ai'} htmlFor="pp-ai">
          <Switch id="pp-ai" checked={!!profile.aiConsentAt} onChange={(on) => change('ai', { aiConsent: on })} />
        </SettingRow>
      </Section>

      <ConfirmDangerModal
        open={confirmOff}
        title={t('member.settings.trackingOffTitle')}
        consequences={[t('member.settings.trackingOffBody')]}
        confirmText={t('member.settings.trackingOff')}
        loading={save.isPending}
        onCancel={() => setConfirmOff(false)}
        onConfirm={() => change('tracking', { healthDataConsent: false }, () => setConfirmOff(false))}
      />
    </>
  );
};

/** Settings and consents (Design.md 8.5); current values from GET /me/profile. */
export const SettingsPage = () => {
  const { t } = useTranslation();
  const profile = useProfile();
  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.settings.title')} back="/app/me" />
      {profile.isLoading ? (
        <PageSkeleton variant="form" />
      ) : profile.error || !profile.data ? (
        <QueryError error={profile.error} onRetry={() => void profile.refetch()} />
      ) : (
        <SettingsForm profile={profile.data} />
      )}
    </div>
  );
};

export default SettingsPage;
