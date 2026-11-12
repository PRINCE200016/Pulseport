import { useEffect, useState } from 'react';
import { Button, InputNumber, Select } from 'antd';
import { QuickLogSheet } from '../../workoutLog/QuickLogSheet';
import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { toast } from '../../../app/navigation';
import { Sheet } from '../../../components/Sheet';
import { ConfirmDangerModal } from '../../../components/ui/controls';
import { FieldShell } from '../../../components/form/form';
import { formatMinutes, formatNumber } from '../../../utils/format';
import { meKeys, type DayLogDto, type WorkoutDto, type WorkoutTypeDto } from '../api';
import '../member.css';

/** Spec 8.4: MET × weight × minutes / 60, whole kcal. */
export const estimateKcal = (met: number | undefined, weightKg: number, minutes: number | null) =>
  met && minutes ? Math.round((met * weightKg * minutes) / 60) : 0;

interface WorkoutsProps {
  date: string;
  day?: DayLogDto;
  editable: boolean;
  /** CONSENT_REQUIRED: open the consent sheet, then run `retry`. */
  onConsentRequired: (retry: () => void) => void;
}

type Draft = { id?: number; workoutTypeId?: number; durationMinutes: number | null };

/** Today's workouts with add, edit and delete; each saves on its own at once (Design.md 8.5 Log). */
export const Workouts = ({ date, day, editable, onConsentRequired }: WorkoutsProps) => {
  const [quick, setQuick] = useState(false);
  const { t } = useTranslation();
  const client = useQueryClient();
  const [draft, setDraft] = useState<Draft | null>(null);
  const [typeError, setTypeError] = useState<string>();
  const [removing, setRemoving] = useState<WorkoutDto | null>(null);
  const types = useQuery({
    queryKey: meKeys.workoutTypes,
    queryFn: () => http.get<WorkoutTypeDto[]>('/me/workout-types'),
    enabled: draft !== null,
    staleTime: 1000 * 60 * 30,
  });
  const weight = day?.weightKgUsed ?? 70;
  const met = types.data?.find((type) => type.id === draft?.workoutTypeId)?.metValue;
  useEffect(() => setTypeError(undefined), [draft?.workoutTypeId]);

  const refresh = () => {
    void client.invalidateQueries({ queryKey: meKeys.day(date) });
    void client.invalidateQueries({ queryKey: meKeys.home });
  };
  const handleError = (error: unknown, retry: () => void) => {
    const apiError = toApiError(error);
    if (apiError.code === 'CONSENT_REQUIRED') return onConsentRequired(retry);
    if (apiError.code === 'NOT_FOUND') {
      refresh();
      setDraft(null);
      return toast.error(t('member.workouts.gone'));
    }
    const typeField = apiError.fieldErrors.find((f) => f.field === 'workoutTypeId');
    if (typeField) return setTypeError(t('member.workouts.typeInactive'));
    toast.error(apiError.fieldErrors[0]?.message ?? apiError.message ?? t('errors.generic'));
  };

  const save = useMutation({
    mutationFn: (d: Draft) =>
      d.id
        ? http.put<WorkoutDto>(`/me/workouts/${d.id}`, { workoutTypeId: d.workoutTypeId, durationMinutes: d.durationMinutes })
        : http.post<WorkoutDto>('/me/workouts', { date, workoutTypeId: d.workoutTypeId, durationMinutes: d.durationMinutes }),
    onSuccess: (data) => {
      refresh();
      setDraft(null);
      toast.success(data.buddyReaction || t('member.log.saved'));
    },
    onError: (error, d) => handleError(error, () => save.mutate(d)),
  });

  const remove = useMutation({
    mutationFn: (id: number) => http.delete(`/me/workouts/${id}`),
    onSuccess: () => {
      refresh();
      setRemoving(null);
      toast.success(t('member.workouts.removed'));
    },
    onError: (error, id) => {
      setRemoving(null);
      handleError(error, () => remove.mutate(id));
    },
  });

  const workouts = day?.workouts ?? [];
  const valid = !!draft?.workoutTypeId && !!draft.durationMinutes && draft.durationMinutes >= 1 && draft.durationMinutes <= 600;

  return (
    <div className="pp-workouts">
      {workouts.length === 0 ? (
        <p className="pp-muted">{t('member.workouts.none')}</p>
      ) : (
        <ul className="pp-workout-list">
          {workouts.map((w) => (
            <li key={w.id} className="pp-workout-row">
              <span className="pp-workout-row__text">
                <span className="pp-workout-row__name">{w.workoutTypeName}</span>
                <span className="pp-workout-row__meta">
                  {formatMinutes(w.durationMinutes)} · {t('member.workouts.kcal', { value: formatNumber(w.caloriesBurned ?? 0) })}
                </span>
              </span>
              {editable && (
                <span className="pp-workout-row__actions">
                  <Button
                    type="text"
                    icon={<EditOutlined />}
                    aria-label={t('member.workouts.editLabel', { name: w.workoutTypeName })}
                    onClick={() => setDraft({ id: w.id, workoutTypeId: w.workoutTypeId, durationMinutes: w.durationMinutes ?? null })}
                  />
                  <Button
                    type="text"
                    icon={<DeleteOutlined />}
                    aria-label={t('member.workouts.removeLabel', { name: w.workoutTypeName })}
                    onClick={() => setRemoving(w)}
                  />
                </span>
              )}
            </li>
          ))}
        </ul>
      )}
      {editable && (
        <div className="pp-workouts__add">
          {/* The quick log (D94) is the main way; a typed activity (running, yoga...) stays one tap away */}
          <Button size="large" type="primary" icon={<PlusOutlined />} onClick={() => setQuick(true)}>
            {t('workoutLog.log')}
          </Button>
          <Button size="large" type="text" onClick={() => setDraft({ durationMinutes: 30 })}>
            {t('member.workouts.addByType')}
          </Button>
        </div>
      )}
      <QuickLogSheet open={quick} date={date} onClose={() => setQuick(false)} />

      <Sheet
        open={draft !== null}
        onClose={() => setDraft(null)}
        title={draft?.id ? t('member.workouts.editTitle') : t('member.workouts.add')}
        footer={
          <div className="pp-sheet-footer">
            <Button size="large" type="primary" loading={save.isPending} disabled={!valid} onClick={() => draft && save.mutate(draft)}>
              {draft?.id ? t('member.workouts.save') : t('member.workouts.add')}
            </Button>
          </div>
        }
      >
        {draft && (
          <div className="pp-form-stack">
            <FieldShell label={t('member.workouts.type')} error={typeError}>
              {({ inputId, describedBy, invalid }) => (
                <Select
                  id={inputId}
                  showSearch
                  optionFilterProp="label"
                  loading={types.isLoading}
                  placeholder={t('member.workouts.typePlaceholder')}
                  value={draft.workoutTypeId}
                  onChange={(workoutTypeId: number) => setDraft({ ...draft, workoutTypeId })}
                  options={(types.data ?? []).map((type) => ({ value: type.id!, label: type.name }))}
                  status={invalid ? 'error' : undefined}
                  aria-describedby={describedBy}
                />
              )}
            </FieldShell>
            <FieldShell label={t('member.workouts.minutes')} hint={t('member.workouts.minutesHint')}>
              {({ inputId, describedBy }) => (
                <InputNumber
                  id={inputId}
                  className="pp-number-input"
                  min={1}
                  max={600}
                  precision={0}
                  inputMode="numeric"
                  value={draft.durationMinutes}
                  onChange={(durationMinutes) => setDraft({ ...draft, durationMinutes })}
                  aria-describedby={describedBy}
                />
              )}
            </FieldShell>
            <p className="pp-workouts__estimate" aria-live="polite">
              {t('member.workouts.estimate', { value: formatNumber(estimateKcal(met, weight, draft.durationMinutes)) })}
            </p>
          </div>
        )}
      </Sheet>

      <ConfirmDangerModal
        open={removing !== null}
        title={t('member.workouts.removeTitle')}
        confirmText={t('member.workouts.remove')}
        loading={remove.isPending}
        onConfirm={() => removing?.id && remove.mutate(removing.id)}
        onCancel={() => setRemoving(null)}
      />
    </div>
  );
};
