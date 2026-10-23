import { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { App, Button } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page, type Schemas } from '../../api/http';
import { EmptyState, PageHeader, PageSkeleton, Section, StatCard, StatGrid } from '../../components/ui/Page';
import { QueryError, usePagedQuery } from '../../components/ui/data';
import { StatusTag } from '../../components/StatusTag';
import { FeatureGate } from '../../components/plans/features';
import { applyServerErrors, NumberField } from '../../components/form/form';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDay, formatNumber } from '../../utils/format';
import { useStaff } from './api';
import './staff.css';

type Referral = Schemas['ManageReferralDto'];
type Summary = Schemas['ReferralSummaryDto'];

const referralKeys = {
  summary: ['staff', 'referrals', 'summary'] as const,
  list: ['staff', 'referrals', 'list'] as const,
};

/** Member referrals (M7.8): totals, the owner's reward setting and who referred whom. */
export const ReferralsPage = () => (
  <FeatureGate feature="REFERRALS">
    <Referrals />
  </FeatureGate>
);

const Referrals = () => {
  const { t } = useTranslation();
  const { isOwner } = useStaff();
  const { values, set } = useUrlState(['page'] as const);
  const page = Math.max(0, Number(values.page ?? 0) || 0);
  const summary = useQuery({ queryKey: referralKeys.summary, queryFn: () => http.get<Summary>('/manage/referrals/summary') });
  const list = usePagedQuery<Referral>({
    queryKey: referralKeys.list,
    fetchPage: (p) => http.get<Page<Referral>>('/manage/referrals', { page: p, size: 20 }),
    page,
    accumulate: true,
  });
  const s = summary.data;
  return (
    <div className="pp-page">
      <PageHeader title={t('staff.referrals.title')} subtitle={t('staff.referrals.subtitle')} />
      <StatGrid>
        <StatCard label={t('staff.referrals.total')} value={formatNumber(s?.total ?? 0)} loading={summary.isLoading} />
        <StatCard label={t('staff.referrals.joined')} value={formatNumber(s?.joined ?? 0)} loading={summary.isLoading} />
        <StatCard label={t('staff.referrals.waiting')} value={formatNumber(s?.pending ?? 0)} loading={summary.isLoading} />
        <StatCard label={t('staff.referrals.daysGiven')} value={formatNumber(s?.daysGiven ?? 0)} loading={summary.isLoading} />
      </StatGrid>
      {s && (isOwner ? <RewardForm rewardDays={s.rewardDays ?? 0} /> : <p className="pp-muted">{rewardText(t, s.rewardDays ?? 0)}</p>)}
      <Section title={t('staff.referrals.listTitle')} id="pp-referrals-list">
        {list.isLoading ? (
          <PageSkeleton variant="list" />
        ) : list.error && !list.items.length ? (
          <QueryError error={list.error} onRetry={list.refetch} />
        ) : !list.items.length ? (
          <EmptyState title={t('staff.referrals.empty')} description={t('staff.referrals.emptyHint')} />
        ) : (
          <>
            <ul className="pp-staff-list">
              {list.items.map((r) => (
                <li key={r.id} className="pp-surface pp-staff-card">
                  <div className="pp-staff-card__top">
                    <span className="pp-staff-card__title">{r.referredName}</span>
                    <StatusTag status={`REFERRAL_${r.status}`} />
                  </div>
                  <p className="pp-staff-card__meta">
                    {[
                      t('staff.referrals.by', { name: r.referrerName, code: r.referrerCode ?? '' }).trim(),
                      formatDay(r.createdAt),
                      r.status === 'REWARDED' ? t('staff.referrals.daysAdded', { count: r.rewardDays ?? 0 }) : null,
                    ]
                      .filter(Boolean)
                      .join(' · ')}
                  </p>
                </li>
              ))}
            </ul>
            {page + 1 < list.totalPages && (
              <Button block size="large" loading={list.isFetchingMore} onClick={() => set({ page: String(page + 1) })}>
                {t('list.loadMore')}
              </Button>
            )}
          </>
        )}
      </Section>
    </div>
  );
};

const rewardText = (t: (key: string, options?: Record<string, unknown>) => string, days: number) =>
  days > 0 ? t('staff.referrals.rewardOn', { count: days }) : t('staff.referrals.rewardOff');

const rewardSchema = z.object({ rewardDays: z.number().int().min(0).max(60) });
type RewardForm = z.infer<typeof rewardSchema>;

/** Owner: bonus days per approved friend; 0 turns rewards off. */
const RewardForm = ({ rewardDays }: { rewardDays: number }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const { control, handleSubmit, setError, reset, formState } = useForm<RewardForm>({ resolver: zodResolver(rewardSchema), defaultValues: { rewardDays } });
  useEffect(() => reset({ rewardDays }), [rewardDays, reset]);
  const save = useMutation({
    mutationFn: (v: RewardForm) => http.put<Summary>('/owner/referral-settings', v),
    onSuccess: (s) => {
      void message.success(t('staff.referrals.saved'), 2.5);
      client.setQueryData(referralKeys.summary, s);
    },
    onError: (error) => applyServerErrors(error, setError),
  });
  return (
    <Section title={t('staff.referrals.rewardTitle')} id="pp-referrals-reward">
      <form className="pp-form-stack" onSubmit={handleSubmit((v) => save.mutate(v))} noValidate>
        <p className="pp-muted">{rewardText(t, rewardDays)}</p>
        <NumberField control={control} name="rewardDays" label={t('staff.referrals.rewardDays')} hint={t('staff.referrals.rewardHint')} min={0} max={60} step={1} />
        <div>
          <Button type="primary" htmlType="submit" loading={save.isPending} disabled={!formState.isDirty}>
            {t('staff.referrals.saveReward')}
          </Button>
        </div>
      </form>
    </Section>
  );
};
