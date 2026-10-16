import { Link, Outlet } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Logo } from '../components/brand/PulseTrace';
import { HeroPhotoLayer } from '../components/brand/HeroBanner';
import { LanguageSwitch } from '../components/PreferenceSwitches';
import { OfflineBar } from '../components/StatusBanner';
import { useRouteEnter } from '../components/motion/useRouteEnter';
import './shell.css';
import './public.css';

/**
 * Unauthenticated pages and status pages (Design.md 6.1): edge to edge on phone, a centred 480 px
 * column from md on a full-page gym photo (D46). The landing page opts into full width.
 */
export const PublicLayout = ({ wide = false }: { wide?: boolean }) => {
  const { t } = useTranslation();
  const mainRef = useRouteEnter<HTMLElement>();
  return (
    <div className={wide ? 'pp-public' : 'pp-public pp-public--backdrop'}>
      {!wide && (
        <div className="pp-public__backdrop" aria-hidden="true">
          <HeroPhotoLayer photo="signIn" />
        </div>
      )}
      <a className="pp-skip-link" href="#main">
        {t('nav.skipToContent')}
      </a>
      <header className="pp-topbar pp-public__bar">
        <Link to="/" className="pp-topbar__title" aria-label={t('nav.startLink')}>
          <Logo />
        </Link>
        <LanguageSwitch />
      </header>
      <OfflineBar />
      <main id="main" tabIndex={-1} ref={mainRef} className={wide ? 'pp-public__main pp-public__main--wide' : 'pp-public__main'}>
        <Outlet />
      </main>
    </div>
  );
};
