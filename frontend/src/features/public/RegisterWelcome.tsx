import type { ReactNode } from 'react';
import { Button, Collapse } from 'antd';
import {
  BarChartOutlined,
  BellOutlined,
  BranchesOutlined,
  CommentOutlined,
  GlobalOutlined,
  MobileOutlined,
  PictureOutlined,
  QrcodeOutlined,
} from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { PulseTrace } from '../../components/brand/PulseTrace';
import { StickyActionBar } from '../../components/ui/controls';
import { Pricing } from './LandingPage';
import './public-screens.css';

const FEATURES: { key: string; icon: ReactNode }[] = [
  { key: 'qr', icon: <QrcodeOutlined /> },
  { key: 'page', icon: <PictureOutlined /> },
  { key: 'renewals', icon: <BellOutlined /> },
  { key: 'app', icon: <MobileOutlined /> },
  { key: 'pulsy', icon: <CommentOutlined /> },
  { key: 'branches', icon: <BranchesOutlined /> },
  { key: 'reports', icon: <BarChartOutlined /> },
  { key: 'language', icon: <GlobalOutlined /> },
];
const FAQ = ['after', 'members', 'phone', 'privacy', 'language'] as const;

/**
 * The welcome page the platform registration QR opens (Design.md 8.10, add-on W2): what PulsePort
 * does for a gym, how joining works, live plans and honest answers, then "Register your gym".
 */
export const RegisterWelcome = ({ onStart, referredBy }: { onStart: () => void; referredBy?: string }) => {
  const { t } = useTranslation();
  return (
    <div className="pp-reg-welcome">
      <section className="pp-reg-welcome__hero" aria-labelledby="pp-reg-welcome-title">
        <PulseTrace width={140} />
        <h1 id="pp-reg-welcome-title" className="pp-reg-welcome__title">
          {t('public.welcome.title')}
        </h1>
        <p className="pp-reg-welcome__lead">{t('public.welcome.lead')}</p>
        {referredBy && <p className="pp-reg-welcome__ref">{t('public.welcome.referred', { code: referredBy })}</p>}
      </section>

      <section className="pp-landing__section" aria-labelledby="pp-reg-features">
        <h2 id="pp-reg-features" className="pp-landing__h2">
          {t('public.welcome.featuresTitle')}
        </h2>
        <ul className="pp-reg-welcome__features">
          {FEATURES.map((f) => (
            <li key={f.key} className="pp-reg-welcome__feature">
              <span className="pp-reg-welcome__icon" aria-hidden="true">
                {f.icon}
              </span>
              <span>
                <span className="pp-reg-welcome__feature-title">{t(`public.welcome.features.${f.key}.title`)}</span>
                <span className="pp-reg-welcome__feature-body">{t(`public.welcome.features.${f.key}.body`)}</span>
              </span>
            </li>
          ))}
        </ul>
      </section>

      <section className="pp-landing__section" aria-labelledby="pp-reg-steps">
        <h2 id="pp-reg-steps" className="pp-landing__h2">
          {t('public.welcome.stepsTitle')}
        </h2>
        <ol className="pp-reg-welcome__steps">
          {[1, 2, 3].map((n) => (
            <li key={n}>
              <span className="pp-reg-welcome__step-n" aria-hidden="true">
                {n}
              </span>
              <span>
                <span className="pp-reg-welcome__feature-title">{t(`public.welcome.step${n}Title`)}</span>
                <span className="pp-reg-welcome__feature-body">{t(`public.welcome.step${n}Body`)}</span>
              </span>
            </li>
          ))}
        </ol>
      </section>

      <Pricing />

      <section className="pp-landing__section" aria-labelledby="pp-reg-faq">
        <h2 id="pp-reg-faq" className="pp-landing__h2">
          {t('public.welcome.faqTitle')}
        </h2>
        <Collapse
          accordion
          items={FAQ.map((q) => ({
            key: q,
            label: t(`public.welcome.faq.${q}.q`),
            children: <p className="pp-flush">{t(`public.welcome.faq.${q}.a`)}</p>,
          }))}
        />
      </section>

      <StickyActionBar>
        <Button type="primary" size="large" onClick={onStart}>
          {t('public.welcome.start')}
        </Button>
      </StickyActionBar>
    </div>
  );
};
