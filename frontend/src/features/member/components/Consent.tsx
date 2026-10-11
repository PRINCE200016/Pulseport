import { Button } from 'antd';
import { useTranslation } from 'react-i18next';
import { Sheet } from '../../../components/Sheet';
import { toast } from '../../../app/navigation';
import { toApiError } from '../../../api/errors';
import { useSaveSettings } from '../api';
import '../member.css';

/** What tracking stores and who sees it, then the two choices (Design.md 8.5 Home). */
const ConsentBody = ({ onEnabled, onDismiss }: { onEnabled?: () => void; onDismiss: () => void }) => {
  const { t } = useTranslation();
  const save = useSaveSettings();
  const enable = () =>
    save.mutate(
      { healthDataConsent: true },
      {
        onSuccess: () => onEnabled?.(),
        onError: (error) => toast.error(toApiError(error).message ?? t('errors.generic')),
      },
    );
  return (
    <>
      <p className="pp-consent__text">{t('member.consent.body')}</p>
      <p className="pp-consent__text pp-muted">{t('member.consent.who')}</p>
      <div className="pp-consent__actions">
        <Button type="primary" size="large" loading={save.isPending} onClick={enable}>
          {t('member.consent.turnOn')}
        </Button>
        <Button type="text" size="large" onClick={onDismiss}>
          {t('member.consent.notNow')}
        </Button>
      </div>
    </>
  );
};

/** Home: replaces the ring while health-data consent is missing. */
export const ConsentCard = ({ onDismiss }: { onDismiss: () => void }) => {
  const { t } = useTranslation();
  return (
    <section className="pp-member-card pp-consent" aria-labelledby="pp-consent-title">
      <h2 id="pp-consent-title" className="pp-member-card__title">
        {t('member.consent.title')}
      </h2>
      <ConsentBody onDismiss={onDismiss} />
    </section>
  );
};

/** Log: a save answered CONSENT_REQUIRED; after consent the save runs again (Design.md 9). */
export const ConsentSheet = ({ open, onClose, onEnabled }: { open: boolean; onClose: () => void; onEnabled: () => void }) => {
  const { t } = useTranslation();
  return (
    <Sheet open={open} onClose={onClose} title={t('member.consent.title')}>
      <ConsentBody
        onDismiss={onClose}
        onEnabled={() => {
          onClose();
          onEnabled();
        }}
      />
    </Sheet>
  );
};
