import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../../api/http';
import { EmptyState, PageHeader, PageSkeleton, Section } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { StatusTag } from '../../../components/StatusTag';
import { BenefitList } from '../../../components/plans/PlanBenefits';
import { formatDay, formatNumber } from '../../../utils/format';
import { meKeys, type MembershipDto, type MyMembershipDto } from '../api';
import { MembershipStateTag } from '../components/MembershipAlert';
import { paid, ReceiptButton, usePaymentText } from '../../../components/receipt/ReceiptButton';
import '../member.css';

const Period = ({ m }: { m: MembershipDto }) => {
  const { t } = useTranslation();
  return <>{t('member.membership.period', { start: formatDay(m.startDate), end: formatDay(m.endDate) })}</>;
};

/** Membership (Design.md 8.5): state, current and upcoming periods, history. Renewal is at reception. */
export const MembershipPage = () => {
  const { t } = useTranslation();
  const paymentText = usePaymentText();
  const query = useQuery({ queryKey: meKeys.membership, queryFn: () => http.get<MyMembershipDto>('/me/membership') });
  const data = query.data;
  const history = data?.history ?? [];

  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.membership.title')} back="/app" />
      {query.isLoading ? (
        <PageSkeleton variant="detail" />
      ) : query.error || !data ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : !data.current && !data.upcoming && history.length === 0 ? (
        <EmptyState title={t('member.membership.none')} />
      ) : (
        <>
          <section className="pp-member-card pp-membership-state">
            <MembershipStateTag state={data.state} />
            {data.daysLeft != null && data.state !== 'EXPIRED' && (
              <p className="pp-membership-state__days">
                <span className="pp-stat pp-membership-state__number">{formatNumber(data.daysLeft)}</span>{' '}
                {t('member.membership.daysLeft', { count: data.daysLeft })}
              </p>
            )}
            {data.paidUntil && <p className="pp-muted">{t('member.me.paidUntil', { date: formatDay(data.paidUntil) })}</p>}
          </section>

          {data.frozenUntil && (
            <p className="pp-freeze-note" role="status">
              {t('member.membership.frozen', { from: formatDay(data.frozenFrom), to: formatDay(data.frozenUntil) })}
            </p>
          )}

          <MyTraining frozen={!!data.frozenUntil} />

          {data.current && (
            <Section title={t('member.membership.current')}>
              <dl className="pp-kv">
                <div>
                  <dt>{t('member.membership.plan')}</dt>
                  <dd>{data.current.planName}</dd>
                </div>
                <div>
                  <dt>{t('member.membership.dates')}</dt>
                  <dd>
                    <Period m={data.current} />
                  </dd>
                </div>
              </dl>
              {data.planDescription && <p className="pp-plan-description">{data.planDescription}</p>}
              {!!data.planBenefits?.length && (
                <div className="pp-membership-benefits">
                  <h3 className="pp-membership-benefits__title">{t('plans.includes')}</h3>
                  <BenefitList benefits={data.planBenefits} />
                </div>
              )}
            </Section>
          )}

          {data.upcoming && (
            <Section title={t('member.membership.upcoming')}>
              <dl className="pp-kv">
                <div>
                  <dt>{t('member.membership.plan')}</dt>
                  <dd>{data.upcoming.planName}</dd>
                </div>
                <div>
                  <dt>{t('member.membership.dates')}</dt>
                  <dd>
                    <Period m={data.upcoming} />
                  </dd>
                </div>
              </dl>
            </Section>
          )}

          {[data.current, data.upcoming].some((m) => m && paid(m).receiptNo != null) && (
            <Section title={t('member.membership.receipts')}>
              <ul className="pp-history">
                {[data.current, data.upcoming].map((m) =>
                  m && paid(m).receiptNo != null ? (
                    <li key={m.id} className="pp-history__row">
                      <span className="pp-history__text">
                        <span className="pp-history__plan">{m.planName}</span>
                        <span className="pp-muted">{paymentText(paid(m))}</span>
                      </span>
                      <ReceiptButton scope="me" membershipId={m.id!} receiptNo={paid(m).receiptNo!} />
                    </li>
                  ) : null,
                )}
              </ul>
            </Section>
          )}

          {history.length > 0 && (
            <Section title={t('member.membership.history')}>
              <ul className="pp-history">
                {history.map((m) => (
                  <li key={m.id} className="pp-history__row">
                    <span className="pp-history__text">
                      <span className="pp-history__plan">{m.planName}</span>
                      <span className="pp-muted">
                        <Period m={m} />
                      </span>
                      {m.status === 'CANCELLED' && m.cancelReason && (
                        <span className="pp-muted">{t('member.membership.reason', { reason: m.cancelReason })}</span>
                      )}
                      {paid(m).receiptNo != null && <span className="pp-muted">{paymentText(paid(m))}</span>}
                    </span>
                    {m.status && <StatusTag status={m.status} />}
                    {paid(m).receiptNo != null && <ReceiptButton scope="me" membershipId={m.id!} receiptNo={paid(m).receiptNo!} />}
                  </li>
                ))}
              </ul>
            </Section>
          )}

          <p className="pp-member-note">{t('member.membership.note')}</p>
        </>
      )}
    </div>
  );
};

export default MembershipPage;

/** Personal training packages with sessions left (M7.5); hidden when there are none. */
const MyTraining = ({ frozen }: { frozen: boolean }) => {
  const { t } = useTranslation();
  const query = useQuery({ queryKey: ['me', 'pt-packages'], queryFn: () => http.get<Schemas['MemberPtPackageDto'][]>('/me/pt-packages') });
  const active = (query.data ?? []).filter((p) => p.status === 'ACTIVE' && !p.expired);
  if (!active.length) return null;
  return (
    <Section title={t('member.membership.training')}>
      <ul className="pp-history">
        {active.map((p) => (
          <li key={p.id} className="pp-history__row pp-member-pt">
            <span className="pp-history__text">
              <span className="pp-history__plan">{p.packageName}</span>
              <span className="pp-muted">{[p.trainerName, t('member.membership.trainingUntil', { date: formatDay(p.endDate) })].filter(Boolean).join(' · ')}</span>
            </span>
            <span className="pp-stat pp-member-pt__left">{t('member.membership.sessionsLeft', { count: p.sessionsLeft ?? 0 })}</span>
          </li>
        ))}
      </ul>
      {frozen && <p className="pp-muted">{t('member.membership.trainingFrozen')}</p>}
    </Section>
  );
};
