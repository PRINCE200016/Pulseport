import { useTranslation } from 'react-i18next';
import { PulseTrace } from '../components/brand/PulseTrace';
import '../components/system.css';

/**
 * Stands in for a screen that a later milestone builds (F2-F4), so every route of the navigation
 * map exists from F1. It never shows sample data.
 */
export const ScreenPlaceholder = ({ milestone }: { milestone: 'F2' | 'F3' | 'F4' }) => {
  const { t } = useTranslation();
  return (
    <section className="pp-error-result" aria-live="polite">
      <PulseTrace flat width={120} />
      <p className="pp-system-screen__body">{t('placeholder.body', { milestone })}</p>
    </section>
  );
};
