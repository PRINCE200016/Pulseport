import { Button } from 'antd';
import { useTranslation } from 'react-i18next';
import { Logo, PulseTrace } from './brand/PulseTrace';
import './system.css';

interface WakingUpScreenProps {
  /** Seconds until the next automatic attempt; null while an attempt is running. */
  retryIn: number | null;
  /** After 30 s: stop retrying on our own and ask the user. */
  gaveUp: boolean;
  /** Past 30 s: still retrying, but the copy explains the longer wait. */
  slow?: boolean;
  onRetry: () => void;
}

/** Cold-start screen, shown only when /health takes more than 3 s (Design.md 7.1, 8.1). */
export const WakingUpScreen = ({ retryIn, gaveUp, slow = false, onRetry }: WakingUpScreenProps) => {
  const { t } = useTranslation();
  return (
    <main className="pp-system-screen" aria-busy={!gaveUp}>
      <Logo />
      <p className="pp-brand-tagline">{t('app.tagline')}</p>
      <PulseTrace animated={!gaveUp} flat={gaveUp} width={200} />
      <div role="status" aria-live="polite">
        <h1 className="pp-system-screen__title">{gaveUp ? t('boot.unreachable') : slow ? t('boot.slow') : t('boot.waking')}</h1>
        {!gaveUp && retryIn !== null && retryIn > 0 && (
          <p className="pp-system-screen__body">{t('boot.retryIn', { count: retryIn })}</p>
        )}
      </div>
      {gaveUp && (
        <Button type="primary" size="large" onClick={onRetry}>
          {t('common.tryAgain')}
        </Button>
      )}
    </main>
  );
};

/** First paint while /health answers quickly: the logo on Chalk, nothing else. */
export const SplashScreen = () => {
  const { t } = useTranslation();
  return (
    <main className="pp-system-screen" aria-busy="true">
      <Logo />
      <p className="pp-brand-tagline">{t('app.tagline')}</p>
      <span className="pp-visually-hidden" role="status">
        {t('common.loading')}
      </span>
    </main>
  );
};
