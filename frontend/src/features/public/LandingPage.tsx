import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { Segmented, Skeleton } from 'antd';
import { CheckOutlined, MinusOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { formatCurrency, formatNumber } from '../../utils/format';
import { ListCard, StatCard } from '../../components/ui/Page';
import { StatusTag } from '../../components/StatusTag';
import { PulseTrace } from '../../components/brand/PulseTrace';
import { BenefitList } from '../../components/plans/PlanBenefits';
import { FeatureList } from '../../components/plans/features';
import { HeroPhotoLayer } from '../../components/brand/HeroBanner';
import { FadeIn, Stagger } from '../../components/motion/motion';
import { useDocumentTitle } from './shared';
import { rememberReferral } from './referral';
import './public-screens.css';

type Plan = Schemas['PublicPlanDto'];
type Cycle = 'MONTHLY' | 'YEARLY';

// shortcut: the contact address comes from the build env until the backend exposes it; set VITE_CONTACT_EMAIL
const CONTACT_EMAIL = (import.meta.env.VITE_CONTACT_EMAIL as string | undefined) || null;

/** `/`: explains PulsePort to gym owners and shows the plans (Design.md 8.1). No sign-up: gyms register via the platform QR. */
export const LandingPage = () => {
  const { t } = useTranslation();
  useDocumentTitle(t('public.landing.docTitle'));
  const { search } = useLocation();
  // A gym's PulsePort ad links here with ?ref=GYM0007; remember it for the registration form (W2)
  useEffect(() => rememberReferral(new URLSearchParams(search).get('ref')), [search]);
  return (
    <div className="pp-landing">
      <Hero />
      <HowItWorks />
      <ForOwners />
      <ForMembers />
      <Pricing />
      <Contact />
      <footer className="pp-landing__footer">
        <PulseTrace width={64} />
        <span>{t('public.landing.footer', { year: new Date().getFullYear() })}</span>
      </footer>
    </div>
  );
};

const Hero = () => {
  const { t } = useTranslation();
  return (
    <section className="pp-hero pp-hero--photo" aria-labelledby="pp-hero-title">
      <HeroPhotoLayer photo="gym" />
      <FadeIn className="pp-hero__text">
        <h1 id="pp-hero-title" className="pp-hero__title">
          {t('public.landing.heroTitle')}
        </h1>
        <p className="pp-hero__sub">{t('public.landing.heroSub')}</p>
        <div className="pp-hero__ctas">
          <a href="#pricing" className="pp-button-link pp-pressable">
            {t('public.landing.seePricing')}
          </a>
          <Link to="/login" className="pp-landing__secondary pp-pressable">
            {t('public.landing.logIn')}
          </Link>
        </div>
      </FadeIn>
      <FadeIn className="pp-hero__visual" delay={0.08}>
        <ProductPreview />
      </FadeIn>
    </section>
  );
};

/** Real PulsePort components with sample data, framed and labelled as such (no drawn fake UI). */
const ProductPreview = () => {
  const { t } = useTranslation();
  return (
    <figure className="pp-preview">
      <div className="pp-preview__frame" aria-hidden="true">
        <p className="pp-preview__gym">{t('public.landing.previewGym')}</p>
        <div className="pp-preview__stats">
          <StatCard label={t('public.landing.previewPending')} value={formatNumber(4)} tone="attention" />
          <StatCard label={t('public.landing.previewRenewals')} value={formatNumber(12)} />
          <StatCard label={t('public.landing.previewActive')} value={formatNumber(318)} />
        </div>
        <ListCard title="Priya Nair" status={<StatusTag status="ACTIVE" />} meta="GYM0007-M0042" keyValue={t('public.landing.previewPlan')} />
      </div>
      <figcaption className="pp-preview__caption">{t('public.landing.previewCaption')}</figcaption>
    </figure>
  );
};

const HowItWorks = () => {
  const { t } = useTranslation();
  const steps = ['Scan', 'Approve', 'Track'] as const;
  return (
    <section className="pp-landing__section" aria-labelledby="pp-how-title">
      <h2 id="pp-how-title" className="pp-landing__h2">
        {t('public.landing.howTitle')}
      </h2>
      <ol className="pp-how">
        {steps.map((step) => (
          <li key={step} className="pp-how__step">
            <h3 className="pp-how__title">{t(`public.landing.how${step}Title`)}</h3>
            <p className="pp-how__body">{t(`public.landing.how${step}Body`)}</p>
          </li>
        ))}
      </ol>
    </section>
  );
};

const ForOwners = () => {
  const { t } = useTranslation();
  return (
    <section className="pp-landing__section pp-split" aria-labelledby="pp-owners-title">
      <div className="pp-split__lead">
        <h2 id="pp-owners-title" className="pp-landing__h2">
          {t('public.landing.ownersTitle')}
        </h2>
        <p className="pp-landing__lead">{t('public.landing.ownersLead')}</p>
      </div>
      <dl className="pp-points">
        {[1, 2, 3, 4].map((n) => (
          <div key={n} className="pp-points__item">
            <dt>{t(`public.landing.ownersPoint${n}Title`)}</dt>
            <dd>{t(`public.landing.ownersPoint${n}Body`)}</dd>
          </div>
        ))}
      </dl>
    </section>
  );
};

const ForMembers = () => {
  const { t } = useTranslation();
  return (
    <section className="pp-landing__section pp-members" aria-labelledby="pp-members-title">
      <PulseTrace width={200} className="pp-members__trace" />
      <h2 id="pp-members-title" className="pp-landing__h2">
        {t('public.landing.membersTitle')}
      </h2>
      <p className="pp-landing__lead">{t('public.landing.membersLead')}</p>
      <ul className="pp-members__list">
        {[1, 2, 3, 4].map((n) => (
          <li key={n}>
            <CheckOutlined aria-hidden="true" />
            <span>{t(`public.landing.membersPoint${n}`)}</span>
          </li>
        ))}
      </ul>
      <div className="pp-buddy-note">
        <p className="pp-buddy-note__title">{t('public.landing.buddyTitle')}</p>
        <p className="pp-buddy-note__body">{t('public.landing.buddyBody')}</p>
      </div>
    </section>
  );
};

const ContactLink = () => {
  const { t } = useTranslation();
  return CONTACT_EMAIL ? (
    <a href={`mailto:${CONTACT_EMAIL}`} className="pp-landing__email">
      {CONTACT_EMAIL}
    </a>
  ) : (
    <p className="pp-landing__lead">{t('public.landing.contactNoEmail')}</p>
  );
};

export const Pricing = () => {
  const { t } = useTranslation();
  const plans = useQuery({
    queryKey: ['public', 'subscription-plans'],
    queryFn: () => http.get<Plan[]>('/public/subscription-plans'),
    staleTime: 5 * 60_000,
  });
  const cycles = [...new Set((plans.data ?? []).map((p) => p.billingCycle).filter(Boolean))] as Cycle[];
  const [chosen, setChosen] = useState<Cycle>('MONTHLY');
  const cycle = cycles.includes(chosen) ? chosen : cycles[0];
  const shown = (plans.data ?? []).filter((p) => p.billingCycle === cycle);

  return (
    <section id="pricing" className="pp-landing__section" aria-labelledby="pp-pricing-title">
      <h2 id="pp-pricing-title" className="pp-landing__h2">
        {t('public.landing.pricingTitle')}
      </h2>
      {plans.isLoading ? (
        <div className="pp-plans" aria-busy="true">
          <span className="pp-visually-hidden" role="status">
            {t('common.loading')}
          </span>
          {[0, 1].map((i) => (
            <div key={i} className="pp-plan">
              <Skeleton active paragraph={{ rows: 4 }} />
            </div>
          ))}
        </div>
      ) : plans.error || !shown.length ? (
        // Plans failed or none are active: the page stays useful without them (Design.md 8.1)
        <div className="pp-pricing-fallback">
          <p className="pp-pricing-fallback__title">{t('public.landing.contactForPricing')}</p>
          <ContactLink />
        </div>
      ) : (
        <>
          <p className="pp-landing__lead">{t('public.landing.pricingLead')}</p>
          {cycles.length > 1 && (
            <Segmented
              className="pp-pricing__toggle"
              aria-label={t('public.landing.billingCycle')}
              value={cycle}
              onChange={(v) => setChosen(v as Cycle)}
              options={[
                { value: 'MONTHLY', label: t('public.landing.monthly') },
                { value: 'YEARLY', label: t('public.landing.yearly') },
              ]}
            />
          )}
          <Stagger as="ul" className="pp-plans" key={cycle}>
            {shown.map((plan) => (
              <PlanCard key={plan.id} plan={plan} />
            ))}
          </Stagger>
        </>
      )}
    </section>
  );
};

const PlanCard = ({ plan }: { plan: Plan }) => {
  const { t } = useTranslation();
  return (
    <article className="pp-plan">
      <h3 className="pp-plan__name">{plan.name}</h3>
      <p className="pp-plan__price">
        <span className="pp-stat">{formatCurrency(plan.price)}</span>
        <span className="pp-plan__per"> {plan.billingCycle === 'YEARLY' ? t('public.landing.perYear') : t('public.landing.perMonth')}</span>
      </p>
      {plan.description && <p className="pp-plan-description">{plan.description}</p>}
      <ul className="pp-plan__facts">
        <li>{t('public.landing.branches', { count: plan.maxBranches ?? 1, n: formatNumber(plan.maxBranches) })}</li>
        <li>
          {plan.maxMembers == null
            ? t('public.landing.membersUnlimited')
            : t('public.landing.members', { count: plan.maxMembers, n: formatNumber(plan.maxMembers) })}
        </li>
        <li className={plan.aiBuddyEnabled ? undefined : 'pp-plan__fact--off'}>
          {plan.aiBuddyEnabled ? <CheckOutlined aria-hidden="true" /> : <MinusOutlined aria-hidden="true" />}
          {plan.aiBuddyEnabled ? t('public.landing.buddyIncluded') : t('public.landing.buddyNotIncluded')}
        </li>
      </ul>
      <BenefitList benefits={plan.benefits} className="pp-plan__benefits" />
      {!!plan.features?.length && (
        <div className="pp-plan__features">
          <span className="pp-plan__features-title">{t('plans.featuresLabel')}</span>
          <FeatureList features={plan.features} />
        </div>
      )}
    </article>
  );
};

const Contact = () => {
  const { t } = useTranslation();
  return (
    <section className="pp-landing__section pp-contact" aria-labelledby="pp-contact-title">
      <h2 id="pp-contact-title" className="pp-landing__h2">
        {t('public.landing.contactTitle')}
      </h2>
      {CONTACT_EMAIL && <p className="pp-landing__lead">{t('public.landing.contactBody')}</p>}
      <ContactLink />
    </section>
  );
};
