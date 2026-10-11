import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { PulseTrace } from './brand/PulseTrace';
import './system.css';

interface ErrorResultProps {
  code: 403 | 404 | 500;
  /** Where "Go to your home" leads; omitted on public pages. */
  home?: string;
  requestId?: string;
}

/** In-shell result for 403 / 404 / 500 (Design.md 7.1, 9). Shows the request id for support. */
export const ErrorResult = ({ code, home, requestId }: ErrorResultProps) => {
  const { t } = useTranslation();
  return (
    <section className="pp-error-result" aria-labelledby="pp-error-title">
      <PulseTrace flat width={120} />
      <h1 id="pp-error-title" className="pp-system-screen__title">
        {t(`errors.page${code}.title`)}
      </h1>
      <p className="pp-system-screen__body">{t(`errors.page${code}.body`)}</p>
      {requestId && <p className="pp-error-result__ref">{t('errors.ref', { requestId })}</p>}
      <Link to={home ?? '/'} className="pp-button-link pp-pressable">
        {home ? t('errors.goHome') : t('errors.goStart')}
      </Link>
    </section>
  );
};
