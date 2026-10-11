import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Button, InputNumber } from 'antd';
import { MinusOutlined, PlusOutlined } from '@ant-design/icons';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { toast } from '../../../app/navigation';
import { PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { StickyActionBar } from '../../../components/ui/controls';
import { FieldShell } from '../../../components/form/form';
import { formatMinutes } from '../../../utils/format';
import { DEFAULT_GOALS, meKeys, useGoals, type GoalsDto } from '../api';
import { SaveButton } from '../components/SaveButton';
import { useLeaveGuard } from '../hooks';
import '../member.css';

const clamp = (v: number, min: number, max: number) => Math.min(Math.max(v, min), max);

const GoalsForm = ({ initial }: { initial: GoalsDto }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const client = useQueryClient();
  const [goals, setGoals] = useState(initial);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const save = useMutation({
    mutationFn: (body: GoalsDto) => http.put<GoalsDto>('/me/goals', body),
    onMutate: () => setErrors({}),
    onSuccess: (data) => {
      client.setQueryData(meKeys.goals, data);
      void client.invalidateQueries({ queryKey: meKeys.home });
      void client.invalidateQueries({ queryKey: meKeys.profile });
      toast.success(t('member.goals.saved'));
    },
    onError: (error) => {
      const apiError = toApiError(error);
      if (apiError.fieldErrors.length) setErrors(Object.fromEntries(apiError.fieldErrors.map((f) => [f.field, f.message])));
      else toast.error(apiError.message ?? t('errors.generic'));
    },
  });
  const dirty = JSON.stringify(goals) !== JSON.stringify(initial);
  useLeaveGuard(dirty && !save.isSuccess);
  useEffect(() => {
    if (save.isSuccess) navigate('/app/me');
  }, [save.isSuccess, navigate]);

  return (
    <div className="pp-form-stack">
      <FieldShell label={t('member.goals.steps')} hint={t('member.goals.stepsHint')} error={errors.stepGoal}>
        {({ inputId, describedBy }) => (
          <InputNumber
            id={inputId}
            className="pp-number-input pp-goal-input"
            min={1000}
            max={100000}
            step={500}
            precision={0}
            inputMode="numeric"
            value={goals.stepGoal}
            onChange={(v) => setGoals({ ...goals, stepGoal: clamp(v ?? 1000, 1000, 100000) })}
            aria-describedby={describedBy}
          />
        )}
      </FieldShell>

      <FieldShell label={t('member.goals.sleep')} hint={t('member.goals.sleepHint')} error={errors.sleepGoalMinutes}>
        {({ inputId, describedBy }) => (
          <div className="pp-stepper" id={inputId} role="group" aria-describedby={describedBy}>
            <Button
              shape="circle"
              size="large"
              icon={<MinusOutlined />}
              aria-label={t('member.goals.sleepLess')}
              disabled={goals.sleepGoalMinutes <= 180}
              onClick={() => setGoals({ ...goals, sleepGoalMinutes: clamp(goals.sleepGoalMinutes - 15, 180, 720) })}
            />
            <span className="pp-stepper__value pp-stat" aria-live="polite">
              {formatMinutes(goals.sleepGoalMinutes)}
            </span>
            <Button
              shape="circle"
              size="large"
              icon={<PlusOutlined />}
              aria-label={t('member.goals.sleepMore')}
              disabled={goals.sleepGoalMinutes >= 720}
              onClick={() => setGoals({ ...goals, sleepGoalMinutes: clamp(goals.sleepGoalMinutes + 15, 180, 720) })}
            />
          </div>
        )}
      </FieldShell>

      <FieldShell label={t('member.goals.water')} hint={t('member.goals.waterHint')} error={errors.waterGoal}>
        {({ inputId, describedBy }) => (
          <InputNumber
            id={inputId}
            className="pp-number-input pp-goal-input"
            min={1}
            max={30}
            step={1}
            precision={0}
            inputMode="numeric"
            value={goals.waterGoal}
            onChange={(v) => setGoals({ ...goals, waterGoal: clamp(v ?? 1, 1, 30) })}
            aria-describedby={describedBy}
          />
        )}
      </FieldShell>

      <Button type="link" className="pp-text-button" onClick={() => setGoals(DEFAULT_GOALS)}>
        {t('member.goals.reset')}
      </Button>

      <StickyActionBar>
        <SaveButton label={t('member.goals.save')} loading={save.isPending} saved={false} onClick={() => save.mutate(goals)} />
      </StickyActionBar>
    </div>
  );
};

/** Goals (Design.md 8.5): steps, sleep in 15-minute steps (sent as minutes) and water. */
export const GoalsPage = () => {
  const { t } = useTranslation();
  const goals = useGoals();
  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.goals.title')} back="/app/me" />
      {goals.isLoading ? (
        <PageSkeleton variant="form" />
      ) : goals.error || !goals.data ? (
        <QueryError error={goals.error} onRetry={() => void goals.refetch()} />
      ) : (
        <GoalsForm initial={goals.data} />
      )}
    </div>
  );
};

export default GoalsPage;
