import { Segmented } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { useState } from 'react';
import { http, type Schemas } from '../../../api/http';
import { EmptyState, PageHeader, PageSkeleton, Section } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { DietView, WorkoutView } from '../../../components/plans/FitPlanView';
import { formatDay } from '../../../utils/format';
import '../member.css';

type MemberPlan = Schemas['MemberPlanDto'];

/** /app/plan (M7.7): the workout and diet plans the gym gave the member; today's workout day opens first. */
const PlanPage = () => {
  const { t } = useTranslation();
  const query = useQuery({ queryKey: ['me', 'plans'], queryFn: () => http.get<MemberPlan[]>('/me/plans') });
  const [picked, setPicked] = useState<'WORKOUT' | 'DIET'>();

  if (query.isLoading) return <PageSkeleton variant="detail" />;
  if (query.error) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  const plans = query.data ?? [];
  const workout = plans.find((p) => p.kind === 'WORKOUT');
  const diet = plans.find((p) => p.kind === 'DIET');
  const kind = picked ?? (workout ? 'WORKOUT' : 'DIET');
  const plan = kind === 'WORKOUT' ? workout : diet;
  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.plan.title')} subtitle={t('member.plan.subtitle')} />
      {!plans.length ? (
        <EmptyState title={t('member.plan.empty')} description={t('member.plan.emptyHint')} />
      ) : (
        <>
          {workout && diet && (
            <Segmented
              block
              value={kind}
              onChange={(v) => setPicked(v as 'WORKOUT' | 'DIET')}
              options={[
                { value: 'WORKOUT', label: t('member.plan.workout') },
                { value: 'DIET', label: t('member.plan.diet') },
              ]}
            />
          )}
          {plan && (
            <Section title={plan.name} id="pp-my-plan">
              <p className="pp-muted">
                {[plan.description, t('member.plan.since', { date: formatDay(plan.startDate) }), plan.assignedByName ? t('member.plan.by', { name: plan.assignedByName }) : null]
                  .filter(Boolean)
                  .join(' · ')}
              </p>
              {plan.kind === 'DIET' ? <DietView diet={plan.diet} /> : <WorkoutView workout={plan.workout} todayDay={plan.todayDay} />}
            </Section>
          )}
        </>
      )}
    </div>
  );
};

export default PlanPage;
