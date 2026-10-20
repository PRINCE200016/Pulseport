import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { EmptyState, PageHeader, PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/data';
import { StatusTag } from '../../components/StatusTag';
import { BenefitList } from '../../components/plans/PlanBenefits';
import { FeatureList } from '../../components/plans/features';
import { Stagger } from '../../components/motion/motion';
import { formatCurrency, formatDate, formatNumber } from '../../utils/format';
import { ownerApi, ownerKeys, type Period } from './api';
import { Kv, PlanLimitMeter } from './shared';
import './owner.css';

const range = (p: Period) => `${formatDate(p.startDate)} - ${formatDate(p.endDate)}`;

export const SubscriptionPage = () => {
  const { t } = useTranslation();
  const query = useQuery({ queryKey: ownerKeys.subscription, queryFn: ownerApi.subscription });

  if (query.isLoading) return <PageSkeleton variant="detail" />;
  if (query.error || !query.data) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  const { plan, current, upcoming, paidUntil, usage, subscriptions = [], gymStatus } = query.data;
  const note = <p className="pp-muted">{t('owner.subscription.note')}</p>;

  if (!current && !upcoming) {
    return (
      <div className="pp-page pp-narrow">
        <PageHeader title={t('nav.mySubscription')} />
        <EmptyState title={t('owner.subscription.none')} />
        {subscriptions.length > 0 && <History items={subscriptions} />}
      </div>
    );
  }

  const inGrace = (current?.daysLeft ?? 0) < 0;

  return (
    <div className="pp-page pp-narrow">
      <PageHeader title={t('nav.mySubscription')} />
      {current && (
        <section className="pp-surface pp-sub-card" aria-labelledby="pp-sub-plan">
          <div className="pp-sub-card__head">
            <h2 id="pp-sub-plan" className="pp-sub-card__title">
              {plan?.name ?? current.planName}
            </h2>
            {gymStatus && <StatusTag status={gymStatus} />}
          </div>
          {plan && (
            <p className="pp-muted">
              {t(`owner.subscription.cycle.${plan.billingCycle}`, { price: formatCurrency(plan.price) })}
            </p>
          )}
          {plan?.description && <p className="pp-plan-description">{plan.description}</p>}
          {inGrace ? (
            <p className="pp-warning-note">
              {t('owner.subscription.grace', { end: formatDate(current.endDate), graceEnd: formatDate(current.graceEndDate) })}
            </p>
          ) : (
            <div className="pp-sub-card__paid">
              <span>{t('owner.subscription.paidUntil', { date: formatDate(paidUntil ?? current.endDate) })}</span>
              <span className="pp-sub-card__days pp-stat">
                {t('owner.subscription.daysLeft', { count: current.daysLeft ?? 0, value: formatNumber(current.daysLeft) })}
              </span>
            </div>
          )}
          <Kv
            items={[
              [t('owner.subscription.period'), range(current)],
              [t('owner.subscription.amount'), formatCurrency(current.amountPaid)],
            ]}
          />
        </section>
      )}

      {upcoming && (
        <section className="pp-surface pp-form-stack" aria-labelledby="pp-sub-upcoming">
          <h2 id="pp-sub-upcoming" className="pp-section__title">
            {t('owner.subscription.upcoming')}
          </h2>
          <Kv
            items={[
              [t('owner.subscription.plan'), upcoming.planName],
              [t('owner.subscription.period'), range(upcoming)],
              [t('owner.subscription.amount'), formatCurrency(upcoming.amountPaid)],
            ]}
          />
        </section>
      )}

      <Section title={t('owner.subscription.usage')} id="pp-sub-usage">
        <PlanLimitMeter used={usage?.branchesUsed} max={usage?.branchesMax} labelKey="owner.meter.branches" />
        <PlanLimitMeter used={usage?.membersUsed} max={usage?.membersMax} labelKey="owner.meter.members" />
        {plan && <p className="pp-muted">{plan.aiBuddyEnabled ? t('owner.subscription.buddyIncluded') : t('owner.subscription.buddyNotIncluded')}</p>}
      </Section>

      {plan && (
        <Section title={t('plans.featuresIncluded')} id="pp-sub-features">
          <FeatureList features={plan.features} showMissing />
        </Section>
      )}

      {!!plan?.benefits?.length && (
        <Section title={t('plans.includes')} id="pp-sub-benefits">
          <BenefitList benefits={plan.benefits} />
        </Section>
      )}

      {subscriptions.length > 0 && <History items={subscriptions} />}
      {note}
    </div>
  );
};

/** Every period, newest first (not paginated by the API). Payment notes are never returned. */
const History = ({ items }: { items: Period[] }) => {
  const { t } = useTranslation();
  return (
    <Section title={t('owner.subscription.history')} id="pp-sub-history">
      <Stagger as="ul" className="pp-history">
        {items.map((p) => (
          <div key={p.id} className="pp-history__row">
            <span className="pp-history__top">
              <span className="pp-history__plan">{p.planName}</span>
              <StatusTag status={p.status ?? ''} />
            </span>
            <span className="pp-history__meta">{range(p)}</span>
            <span className="pp-history__meta">
              {formatCurrency(p.amountPaid)}
              {p.paidOn && ` · ${t('owner.subscription.paidOn', { date: formatDate(p.paidOn) })}`}
            </span>
          </div>
        ))}
      </Stagger>
    </Section>
  );
};
