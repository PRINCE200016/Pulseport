import { Suspense, useEffect, useMemo } from 'react';
import { Outlet, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { useFieldArray, useForm, type Control } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { App, Button, Popconfirm, Segmented } from 'antd';
import { CloseOutlined, PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { EmptyState, PageHeader, PageSkeleton, Section } from '../../components/ui/Page';
import { QueryError, useIsCompact } from '../../components/ui/data';
import { ResponsiveSheet, StickyActionBar } from '../../components/ui/controls';
import { StatusTag } from '../../components/StatusTag';
import { FeatureGate } from '../../components/plans/features';
import { DietView, WorkoutView } from '../../components/plans/FitPlanView';
import '../../components/plans/fitplan.css';
import { applyServerErrors, CheckboxField, DateField, NumberField, SelectField, TextAreaField, TextField } from '../../components/form/form';
import { useUrlState } from '../../hooks/useUrlState';
import { formatDay, isoToday } from '../../utils/format';
import { useStaff } from './api';
import './staff.css';

export type PlanTemplate = Schemas['PlanTemplateDto'];
export type MemberPlan = Schemas['MemberPlanDto'];
type Kind = 'WORKOUT' | 'DIET';

export const fitPlanKeys = {
  templates: ['staff', 'fitplans', 'templates'] as const,
  member: (id: string) => ['staff', 'fitplans', 'member', id] as const,
};

export const usePlanTemplates = () =>
  useQuery({ queryKey: fitPlanKeys.templates, queryFn: () => http.get<PlanTemplate[]>('/manage/plan-templates') });

/** Workout and diet plans (M7.7): the gym's templates by kind. */
export const FitPlansPage = () => (
  <FeatureGate feature="WORKOUT_PLANS">
    <FitPlans />
  </FeatureGate>
);

const FitPlans = () => {
  const { t } = useTranslation();
  const compact = useIsCompact();
  const navigate = useNavigate();
  const { values, set } = useUrlState(['kind'] as const);
  const kind: Kind = values.kind === 'DIET' ? 'DIET' : 'WORKOUT';
  const query = usePlanTemplates();
  const rows = (query.data ?? []).filter((p) => p.kind === kind);
  const add = (
    <Button type="primary" size="large" icon={<PlusOutlined />} onClick={() => navigate(`new?kind=${kind}`)}>
      {t(kind === 'WORKOUT' ? 'staff.plans.addWorkout' : 'staff.plans.addDiet')}
    </Button>
  );
  return (
    <div className="pp-page">
      <PageHeader title={t('staff.plans.title')} subtitle={t('staff.plans.subtitle')} actions={compact ? undefined : add} />
      <div className="pp-scroll-x">
        <Segmented
          value={kind}
          onChange={(v) => set({ kind: v === 'WORKOUT' ? null : String(v) })}
          options={[
            { value: 'WORKOUT', label: t('staff.plans.workouts') },
            { value: 'DIET', label: t('staff.plans.diets') },
          ]}
        />
      </div>
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : !rows.length ? (
        <EmptyState title={t('staff.plans.empty')} description={t('staff.plans.emptyHint')} />
      ) : (
        <ul className="pp-card-list__items">
          {rows.map((p) => (
            <li key={p.id} className="pp-list-card">
              <button type="button" className="pp-list-card__body pp-pressable pp-plain-button" onClick={() => navigate(`edit/${p.id}`)}>
                <span className="pp-list-card__top">
                  <span className="pp-list-card__title">{p.name}</span>
                  <StatusTag status={p.active ? 'ACTIVE' : 'INACTIVE'} />
                </span>
                <span className="pp-list-card__meta">
                  {[
                    p.kind === 'WORKOUT' ? t('staff.plans.days', { count: p.workout?.days?.length ?? 0 }) : t('staff.plans.meals', { count: p.diet?.meals?.length ?? 0 }),
                    p.description,
                  ]
                    .filter(Boolean)
                    .join(' · ')}
                </span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {compact && <StickyActionBar>{add}</StickyActionBar>}
      <Suspense fallback={null}>
        <Outlet />
      </Suspense>
    </div>
  );
};

const text = (max: number) => z.string().trim().min(1).max(max);
const optional = (max: number) => z.string().trim().max(max).optional().or(z.literal(''));
const exerciseSchema = z.object({
  name: text(80),
  sets: z.number().int().min(1).max(20),
  reps: text(20),
  restSeconds: z.number().int().min(0).max(600).nullable().optional(),
  note: optional(120),
});
const mealSchema = z.object({
  name: text(40),
  time: z
    .string()
    .regex(/^(([01]\d|2[0-3]):[0-5]\d)?$/)
    .optional(),
  items: z.string().refine((v) => lines(v).length >= 1 && lines(v).length <= 15 && lines(v).every((l) => l.length <= 80)),
  note: optional(120),
});
const schema = (kind: Kind) =>
  z.object({
    name: text(80),
    description: optional(300),
    active: z.boolean(),
    days: kind === 'WORKOUT' ? z.array(z.object({ name: text(60), exercises: z.array(exerciseSchema).min(1).max(20) })).min(1).max(14) : z.array(z.any()),
    meals: kind === 'DIET' ? z.array(mealSchema).min(1).max(10) : z.array(z.any()),
  });
type PlanForm = {
  name: string;
  description?: string;
  active: boolean;
  days: { name: string; exercises: { name: string; sets: number; reps: string; restSeconds?: number | null; note?: string }[] }[];
  meals: { name: string; time?: string; items: string; note?: string }[];
};

/** One item per line, blanks dropped. */
const lines = (value: string) =>
  value
    .split('\n')
    .map((l) => l.trim())
    .filter(Boolean);

const blankExercise = () => ({ name: '', sets: 3, reps: '10', restSeconds: 60, note: '' });
const blankDay = () => ({ name: '', exercises: [blankExercise()] });
const blankMeal = () => ({ name: '', time: '', items: '', note: '' });

const toForm = (p: PlanTemplate): PlanForm => ({
  name: p.name ?? '',
  description: p.description ?? '',
  active: !!p.active,
  days: (p.workout?.days ?? []).map((d) => ({
    name: d.name ?? '',
    exercises: (d.exercises ?? []).map((e) => ({ name: e.name ?? '', sets: e.sets ?? 3, reps: e.reps ?? '', restSeconds: e.restSeconds ?? null, note: e.note ?? '' })),
  })),
  meals: (p.diet?.meals ?? []).map((m) => ({ name: m.name ?? '', time: m.time ?? '', items: (m.items ?? []).join('\n'), note: m.note ?? '' })),
});

const blank = (s?: string) => (s?.trim() ? s.trim() : undefined);

const toBody = (kind: Kind, v: PlanForm) => ({
  kind,
  name: v.name.trim(),
  description: blank(v.description),
  active: v.active,
  workout:
    kind === 'WORKOUT'
      ? {
          days: v.days.map((d) => ({
            name: d.name.trim(),
            exercises: d.exercises.map((e) => ({ name: e.name.trim(), sets: e.sets, reps: e.reps.trim(), restSeconds: e.restSeconds ?? undefined, note: blank(e.note) })),
          })),
        }
      : undefined,
  diet: kind === 'DIET' ? { meals: v.meals.map((m) => ({ name: m.name.trim(), time: blank(m.time), items: lines(m.items), note: blank(m.note) })) } : undefined,
});

/** plans/new?kind= and plans/edit/:id: the template editor. */
export const PlanTemplateSheet = () => {
  const { t } = useTranslation();
  const { id } = useParams();
  const [params] = useSearchParams();
  const isNew = !id;
  const { base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const list = usePlanTemplates();
  const existing = list.data?.find((p) => String(p.id) === id);
  const kind: Kind = (existing?.kind ?? params.get('kind')) === 'DIET' ? 'DIET' : 'WORKOUT';
  const close = () => navigate(`${base}/fit-plans${kind === 'DIET' ? '?kind=DIET' : ''}`);
  const resolver = useMemo(() => zodResolver(schema(kind)), [kind]);
  const { control, handleSubmit, setError, reset, formState } = useForm<PlanForm>({
    resolver,
    defaultValues: { name: '', description: '', active: true, days: kind === 'WORKOUT' ? [blankDay()] : [], meals: kind === 'DIET' ? [blankMeal()] : [] },
  });
  useEffect(() => {
    if (existing) reset(toForm(existing));
  }, [existing, reset]);
  const save = useMutation({
    mutationFn: (v: PlanForm) => (isNew ? http.post<PlanTemplate>('/manage/plan-templates', toBody(kind, v)) : http.put<PlanTemplate>(`/manage/plan-templates/${id}`, toBody(kind, v))),
    onSuccess: () => {
      void message.success(t('staff.plans.saved'), 2.5);
      void client.invalidateQueries({ queryKey: ['staff', 'fitplans'] });
    },
    onError: (error) => applyServerErrors(error, setError),
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);
  const submit = handleSubmit((v) => save.mutate(v));
  const title = isNew ? t(kind === 'WORKOUT' ? 'staff.plans.addWorkout' : 'staff.plans.addDiet') : t('staff.plans.edit');
  return (
    <ResponsiveSheet
      title={title}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} onClick={submit}>
          {t('staff.plans.save')}
        </Button>
      }
    >
      {!isNew && list.isLoading ? (
        <PageSkeleton variant="list" />
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <TextField control={control} name="name" label={t('staff.plans.name')} maxLength={80} hint={t(kind === 'WORKOUT' ? 'staff.plans.nameHintWorkout' : 'staff.plans.nameHintDiet')} />
          <TextAreaField control={control} name="description" label={t('staff.plans.description')} required={false} maxLength={300} />
          {kind === 'WORKOUT' ? <DaysEditor control={control} /> : <MealsEditor control={control} />}
          <CheckboxField control={control} name="active" label={t('staff.plans.active')} />
        </form>
      )}
    </ResponsiveSheet>
  );
};

const DaysEditor = ({ control }: { control: Control<PlanForm> }) => {
  const { t } = useTranslation();
  const days = useFieldArray({ control, name: 'days' });
  return (
    <>
      {days.fields.map((day, index) => (
        <fieldset key={day.id} className="pp-surface pp-fitplan-editor__block">
          <legend className="pp-fitplan-editor__head">
            {t('fitplan.dayN', { n: index + 1 })}
            {days.fields.length > 1 && (
              <Button type="text" icon={<CloseOutlined />} aria-label={t('staff.plans.removeDay', { n: index + 1 })} onClick={() => days.remove(index)} />
            )}
          </legend>
          <TextField control={control} name={`days.${index}.name`} label={t('staff.plans.dayName')} placeholder={t('staff.plans.dayNamePlaceholder')} maxLength={60} />
          <ExercisesEditor control={control} day={index} />
        </fieldset>
      ))}
      <Button icon={<PlusOutlined />} disabled={days.fields.length >= 14} onClick={() => days.append(blankDay())}>
        {t('staff.plans.addDay')}
      </Button>
    </>
  );
};

const ExercisesEditor = ({ control, day }: { control: Control<PlanForm>; day: number }) => {
  const { t } = useTranslation();
  const exercises = useFieldArray({ control, name: `days.${day}.exercises` });
  return (
    <>
      {exercises.fields.map((e, index) => (
        <div key={e.id} className="pp-fitplan-editor__exercise" role="group" aria-label={t('staff.plans.exerciseN', { n: index + 1 })}>
          <div className="pp-fitplan-editor__wide pp-fitplan-editor__head">
            <TextField control={control} name={`days.${day}.exercises.${index}.name`} label={t('staff.plans.exercise')} maxLength={80} />
            {exercises.fields.length > 1 && (
              <Button type="text" icon={<CloseOutlined />} aria-label={t('staff.plans.removeExercise', { n: index + 1 })} onClick={() => exercises.remove(index)} />
            )}
          </div>
          <NumberField control={control} name={`days.${day}.exercises.${index}.sets`} label={t('staff.plans.sets')} min={1} max={20} step={1} />
          <TextField control={control} name={`days.${day}.exercises.${index}.reps`} label={t('staff.plans.reps')} maxLength={20} />
          <NumberField control={control} name={`days.${day}.exercises.${index}.restSeconds`} label={t('staff.plans.restSeconds')} required={false} min={0} max={600} step={15} />
          <div className="pp-fitplan-editor__wide">
            <TextField control={control} name={`days.${day}.exercises.${index}.note`} label={t('staff.plans.note')} required={false} maxLength={120} />
          </div>
        </div>
      ))}
      <Button icon={<PlusOutlined />} disabled={exercises.fields.length >= 20} onClick={() => exercises.append(blankExercise())}>
        {t('staff.plans.addExercise')}
      </Button>
    </>
  );
};

const MealsEditor = ({ control }: { control: Control<PlanForm> }) => {
  const { t } = useTranslation();
  const meals = useFieldArray({ control, name: 'meals' });
  return (
    <>
      {meals.fields.map((meal, index) => (
        <fieldset key={meal.id} className="pp-surface pp-fitplan-editor__block">
          <legend className="pp-fitplan-editor__head">
            {t('staff.plans.mealN', { n: index + 1 })}
            {meals.fields.length > 1 && (
              <Button type="text" icon={<CloseOutlined />} aria-label={t('staff.plans.removeMeal', { n: index + 1 })} onClick={() => meals.remove(index)} />
            )}
          </legend>
          <TextField control={control} name={`meals.${index}.name`} label={t('staff.plans.mealName')} placeholder={t('staff.plans.mealNamePlaceholder')} maxLength={40} />
          <TextField control={control} name={`meals.${index}.time`} label={t('staff.plans.time')} required={false} type="time" />
          <TextAreaField control={control} name={`meals.${index}.items`} label={t('staff.plans.items')} hint={t('staff.plans.itemsHint')} />
          <TextField control={control} name={`meals.${index}.note`} label={t('staff.plans.note')} required={false} maxLength={120} />
        </fieldset>
      ))}
      <Button icon={<PlusOutlined />} disabled={meals.fields.length >= 10} onClick={() => meals.append(blankMeal())}>
        {t('staff.plans.addMeal')}
      </Button>
    </>
  );
};

/** The member's workout and diet plans on member detail, with Assign and End (M7.7). */
export const MemberPlans = ({ memberId }: { memberId: number }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const { message } = App.useApp();
  const client = useQueryClient();
  const query = useQuery({ queryKey: fitPlanKeys.member(String(memberId)), queryFn: () => http.get<MemberPlan[]>(`/manage/members/${memberId}/plans`) });
  const end = useMutation({
    mutationFn: (kind: Kind) => http.delete(`/manage/members/${memberId}/plans/${kind}`),
    onSuccess: () => {
      void message.success(t('staff.plans.ended'), 2.5);
      void client.invalidateQueries({ queryKey: fitPlanKeys.member(String(memberId)) });
    },
    onError: (error) => void message.error(applyServerErrors(error, () => undefined, { toastOther: false }).message ?? t('errors.generic'), 5),
  });
  return (
    <Section
      title={t('staff.plans.memberTitle')}
      id="pp-member-plans"
      action={
        <Button icon={<PlusOutlined />} onClick={() => navigate('plan')}>
          {t('staff.plans.assign')}
        </Button>
      }
    >
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : !query.data?.length ? (
        <p className="pp-muted">{t('staff.plans.noMemberPlans')}</p>
      ) : (
        <ul className="pp-staff-list">
          {query.data.map((p) => (
            <li key={p.id} className="pp-surface pp-staff-card">
              <div className="pp-staff-card__top">
                <span className="pp-staff-card__title">{p.name}</span>
                <span className="pp-class-count">{t(p.kind === 'DIET' ? 'staff.plans.diet' : 'staff.plans.workout')}</span>
              </div>
              <p className="pp-staff-card__meta">
                {[t('staff.plans.since', { date: formatDay(p.startDate) }), p.assignedByName].filter(Boolean).join(' · ')}
              </p>
              {p.kind === 'WORKOUT' && <WorkoutCompletion memberId={memberId} />}
              <div className="pp-staff-card__actions">
                <Popconfirm title={t('staff.plans.endConfirm')} okText={t('staff.plans.end')} cancelText={t('common.cancel')} onConfirm={() => end.mutate(p.kind as Kind)}>
                  <Button danger>{t('staff.plans.end')}</Button>
                </Popconfirm>
              </div>
            </li>
          ))}
        </ul>
      )}
    </Section>
  );
};

/** How often the member ticked "workout done" (#11, D78): this week and the last 30 days. */
type Completion = { hasPlan?: boolean; done7?: number; planned7?: number; done30?: number; planned30?: number; doneDates?: string[] };

const WorkoutCompletion = ({ memberId }: { memberId: number }) => {
  const { t } = useTranslation();
  const query = useQuery({
    queryKey: [...fitPlanKeys.member(String(memberId)), 'completion'],
    queryFn: () => http.get<Completion>(`/manage/members/${memberId}/plans/workout/completion`),
  });
  const c = query.data;
  if (!c?.hasPlan) return null;
  return (
    <p className="pp-staff-card__meta pp-workout-completion">
      {t('staff.plans.completion', { done7: c.done7 ?? 0, planned7: c.planned7 ?? 0, done30: c.done30 ?? 0, planned30: c.planned30 ?? 0 })}
    </p>
  );
};

const assignSchema = z.object({ templateId: z.number({ message: 'required' }), startDate: z.string().min(1) });
type AssignForm = z.infer<typeof assignSchema>;

/** members/:id/plan: pick a template and a start date; shows a preview of the plan. */
export const AssignPlanSheet = () => {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const { base } = useStaff();
  const { message } = App.useApp();
  const client = useQueryClient();
  const navigate = useNavigate();
  const templates = usePlanTemplates();
  const close = () => navigate(`${base}/members/${id}?tab=membership`);
  const { control, handleSubmit, setError, watch, formState } = useForm<AssignForm>({
    resolver: zodResolver(assignSchema),
    defaultValues: { templateId: undefined as unknown as number, startDate: isoToday() },
  });
  const chosen = templates.data?.find((p) => p.id === watch('templateId'));
  const save = useMutation({
    mutationFn: (v: AssignForm) => http.post<MemberPlan>(`/manage/members/${id}/plans`, v),
    onSuccess: () => {
      void message.success(t('staff.plans.assigned'), 2.5);
      void client.invalidateQueries({ queryKey: fitPlanKeys.member(id) });
    },
    onError: (error) => applyServerErrors(error, setError),
  });
  useEffect(() => {
    if (save.isSuccess) close();
  }, [save.isSuccess]);
  const submit = handleSubmit((v) => save.mutate(v));
  const options = (templates.data ?? [])
    .filter((p) => p.active)
    .map((p) => ({ value: p.id!, label: `${p.name} · ${t(p.kind === 'DIET' ? 'staff.plans.diet' : 'staff.plans.workout')}` }));
  return (
    <ResponsiveSheet
      title={t('staff.plans.assign')}
      onClose={close}
      dirty={formState.isDirty && !save.isSuccess}
      footer={
        <Button type="primary" size="large" loading={save.isPending} disabled={!options.length} onClick={submit}>
          {t('staff.plans.assign')}
        </Button>
      }
    >
      {templates.isLoading ? (
        <PageSkeleton variant="list" />
      ) : !options.length ? (
        <EmptyState title={t('staff.plans.empty')} description={t('staff.plans.emptyHint')} />
      ) : (
        <form className="pp-form-stack" onSubmit={submit} noValidate>
          <SelectField control={control} name="templateId" label={t('staff.plans.choose')} placeholder={t('staff.plans.choosePlaceholder')} options={options} />
          <DateField control={control} name="startDate" label={t('staff.plans.startDate')} hint={t('staff.plans.replaceHint')} />
          {chosen && (chosen.kind === 'DIET' ? <DietView diet={chosen.diet} /> : <WorkoutView workout={chosen.workout} />)}
        </form>
      )}
    </ResponsiveSheet>
  );
};
