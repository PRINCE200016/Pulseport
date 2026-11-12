import { useSearchParams } from 'react-router-dom';
import { App, Button, Segmented } from 'antd';
import { CheckCircleFilled, CheckOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { useState } from 'react';
import { http, type Schemas } from '../../../api/http';
import { toApiError } from '../../../api/errors';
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
  // ?kind=DIET opens the diet plan (Me › My plan › Diet plan, D93)
  const [params] = useSearchParams();
  const [picked, setPicked] = useState<'WORKOUT' | 'DIET' | undefined>(params.get('kind') === 'DIET' ? 'DIET' : undefined);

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
              {plan.kind === 'WORKOUT' && plan.todayDay != null && <WorkoutDone done={!!plan.doneToday} />}
              {plan.kind === 'DIET' ? <DietView diet={plan.diet} /> : <WorkoutView workout={plan.workout} todayDay={plan.todayDay} />}
            </Section>
          )}
        </>
      )}
    </div>
  );
};

/** "Today's workout done" (#11, D78): one tap marks today, Undo clears today only; the trainer sees it. */
const WorkoutDone = ({ done }: { done: boolean }) => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const toggle = useMutation({
    mutationFn: (mark: boolean) => (mark ? http.put('/me/plans/workout/done') : http.delete('/me/plans/workout/done')),
    onSuccess: (_, mark) => {
      client.setQueryData<MemberPlan[]>(['me', 'plans'], (plans) => plans?.map((p) => (p.kind === 'WORKOUT' ? { ...p, doneToday: mark } : p)));
      if (mark) void message.success(t('member.plan.doneToast'), 2.5);
    },
    onError: (error) => void message.error(toApiError(error).message ?? t('errors.generic'), 5),
  });
  return done ? (
    <div className="pp-workout-done pp-workout-done--on" role="status">
      <CheckCircleFilled aria-hidden="true" />
      <span>{t('member.plan.doneToday')}</span>
      <Button type="link" size="small" loading={toggle.isPending} onClick={() => toggle.mutate(false)}>
        {t('member.plan.undo')}
      </Button>
    </div>
  ) : (
    <Button type="primary" size="large" block icon={<CheckOutlined />} loading={toggle.isPending} onClick={() => toggle.mutate(true)}>
      {t('member.plan.markDone')}
    </Button>
  );
};

export default PlanPage;
