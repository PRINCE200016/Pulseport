import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useLocation } from 'react-router-dom';
import { Button } from 'antd';
import { MobileOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { toast } from '../../../app/navigation';
import { PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { StickyActionBar } from '../../../components/ui/controls';
import { FormAlert } from '../../../components/form/form';
import { useUrlState } from '../../../hooks/useUrlState';
import { formatDay, formatMinutes, formatNumber, isoToday } from '../../../utils/format';
import { DEFAULT_GOALS, meKeys, useGoals, type BuddyLogProposal, type DayLogDto, type WeightDto } from '../api';
import { DatePills, QuickStepper, SleepPicker, WaterCounter, WeightInput, sleepDuration, sleepRange, toClock } from '../components/inputs';
import { Workouts } from '../components/Workouts';
import { ConsentSheet } from '../components/Consent';
import { SaveButton, useSavedFlash } from '../components/SaveButton';
import { useLeaveGuard, useOnline } from '../hooks';
import '../member.css';

/** The value came from the Android app (M7.12); typing a new one makes it the member's. */
const FromPhone = () => {
  const { t } = useTranslation();
  return (
    <p className="pp-field__hint pp-from-phone">
      <MobileOutlined aria-hidden="true" /> {t('member.log.fromPhone')}
    </p>
  );
};

interface Draft {
  steps: number | null;
  sleptAt: string;
  wokeAt: string;
  water: number;
  /** Logged in the Android app (D88); kept as it is, since the PUT replaces the whole day. */
  mood: number | null;
}

const draftFrom = (day?: DayLogDto): Draft => ({
  steps: day?.steps ?? null,
  sleptAt: toClock(day?.sleepStart),
  wokeAt: toClock(day?.sleepEnd),
  water: day?.waterGlasses ?? 0,
  mood: day?.mood ?? null,
});

const same = (a: Draft, b: Draft) => a.steps === b.steps && a.sleptAt === b.sleptAt && a.wokeAt === b.wokeAt && a.water === b.water;

/** PUT body: replaces steps, sleep, water and mood; null clears a value (13.2.8, D88). */
export const toDailyLogBody = (date: string, draft: Draft) => ({
  steps: draft.steps,
  ...(draft.sleptAt && draft.wokeAt ? sleepRange(date, draft.sleptAt, draft.wokeAt) : { sleepStart: null, sleepEnd: null }),
  waterGlasses: draft.water,
  mood: draft.mood,
});

const LogSection = ({ id, title, children }: { id: string; title: string; children: ReactNode }) => (
  <section id={id} className="pp-log-section" aria-labelledby={`${id}-title`}>
    <h2 id={`${id}-title`} className="pp-log-section__title">
      {title}
    </h2>
    {children}
  </section>
);

/** Log (Design.md 8.5): one scrolling form in order of frequency, optimistic Save log. */
export const LogPage = () => {
  const { t } = useTranslation();
  const client = useQueryClient();
  const { hash, state } = useLocation();
  const online = useOnline();
  const { values, set } = useUrlState(['date'] as const);
  const today = isoToday();
  const date = values.date || today;
  // "Edit in form" on a Buddy proposal: its values prefill the form for that day, nothing is saved yet
  const proposal = (state as { proposal?: BuddyLogProposal } | null)?.proposal;
  const fromChat = proposal?.date === date ? proposal : undefined;

  const day = useQuery({ queryKey: meKeys.day(date), queryFn: () => http.get<DayLogDto>('/me/logs/daily', { date }) });
  const goals = useGoals().data ?? DEFAULT_GOALS;
  const weights = useQuery({ queryKey: meKeys.weights, queryFn: () => http.get<WeightDto[]>('/me/weights') });
  const lastWeight = weights.data?.[weights.data.length - 1];

  const [draft, setDraft] = useState<Draft>(draftFrom());
  const [loadedFor, setLoadedFor] = useState<string | null>(null);
  const [consentRetry, setConsentRetry] = useState<(() => void) | null>(null);
  const [saveError, setSaveError] = useState<string[]>([]);
  const [weightOpen, setWeightOpen] = useState(false);
  const [weightError, setWeightError] = useState<string>();
  const { saved, flash } = useSavedFlash();

  // A day's values fill the form when that day loads; later refetches never overwrite edits
  useEffect(() => {
    if (day.data && loadedFor !== date) {
      const base = draftFrom(day.data);
      setDraft(fromChat ? { ...base, steps: fromChat.steps ?? base.steps, water: fromChat.waterGlasses ?? base.water } : base);
      setLoadedFor(date);
      setSaveError([]);
    }
  }, [day.data, date, loadedFor, fromChat]);

  // Home rings and chips link here with #steps, #sleep, #water
  const scrolled = useRef(false);
  useEffect(() => {
    if (!hash || !day.data || scrolled.current) return;
    scrolled.current = true;
    document.getElementById(hash.slice(1))?.scrollIntoView({ block: 'start' });
  }, [hash, day.data]);

  const editable = day.data?.editable !== false;
  const dirty = editable && loadedFor === date && !same(draft, draftFrom(day.data));
  useLeaveGuard(dirty);

  const askConsent = (retry: () => void) => setConsentRetry(() => retry);

  const save = useMutation({
    mutationFn: (d: Draft) => http.put<DayLogDto>(`/me/logs/daily/${date}`, toDailyLogBody(date, d)),
    onMutate: async (d) => {
      setSaveError([]);
      await client.cancelQueries({ queryKey: meKeys.day(date) });
      const previous = client.getQueryData<DayLogDto>(meKeys.day(date));
      client.setQueryData<DayLogDto>(meKeys.day(date), (old) => ({
        ...old,
        steps: d.steps ?? undefined,
        waterGlasses: d.water,
        sleepMinutes: sleepDuration(d.sleptAt, d.wokeAt) ?? undefined,
      }));
      return { previous };
    },
    onError: (error, d, context) => {
      client.setQueryData(meKeys.day(date), context?.previous);
      const apiError = toApiError(error);
      if (apiError.code === 'CONSENT_REQUIRED') return askConsent(() => save.mutate(d));
      if (apiError.fieldErrors.length) return setSaveError(apiError.fieldErrors.map((f) => f.message));
      toast.error(apiError.message ?? t('errors.generic'));
    },
    onSuccess: (data) => {
      client.setQueryData(meKeys.day(date), data);
      setDraft(draftFrom(data));
      void client.invalidateQueries({ queryKey: meKeys.home });
      void client.invalidateQueries({ queryKey: ['me', 'progress'] });
      flash();
      // Buddy voice is allowed in log reactions (Design.md 4.2)
      toast.success(data.buddyReaction || t('member.log.saved'));
    },
  });

  const saveWeight = useMutation({
    mutationFn: (weightKg: number) => http.post<WeightDto>('/me/weights', { date, weightKg }),
    onMutate: () => setWeightError(undefined),
    onSuccess: (data) => {
      void client.invalidateQueries({ queryKey: meKeys.weights });
      void client.invalidateQueries({ queryKey: meKeys.day(date) });
      void client.invalidateQueries({ queryKey: ['me', 'progress'] });
      setWeightOpen(false);
      toast.success(data.buddyReaction || t('member.log.saved'));
    },
    onError: (error, weightKg) => {
      const apiError = toApiError(error);
      if (apiError.code === 'CONSENT_REQUIRED') return askConsent(() => saveWeight.mutate(weightKg));
      setWeightError(apiError.fieldErrors[0]?.message ?? apiError.message ?? t('errors.generic'));
    },
  });

  // Sleep times and workouts from a proposal cannot fill the form fields directly: listed as a note
  const chatExtras = [
    fromChat?.sleepMinutes != null && t('member.log.fromChatSleep', { value: formatMinutes(fromChat.sleepMinutes) }),
    ...(fromChat?.workouts ?? []).map((w) => `${w.name} ${formatMinutes(w.minutes)}`),
  ].filter(Boolean) as string[];

  const halfSleep = !!draft.sleptAt !== !!draft.wokeAt;

  return (
    <div className="pp-member-page pp-log">
      <PageHeader title={t('member.log.title')} />
      <DatePills value={date} today={today} onChange={(next) => set({ date: next === today ? null : next })} />

      {day.isLoading ? (
        <PageSkeleton variant="form" />
      ) : day.error || !day.data ? (
        <QueryError error={day.error} onRetry={() => void day.refetch()} />
      ) : (
        <>
          <p className="pp-log__summary" aria-live="polite">
            {date === today ? t('member.log.kcalToday') : t('member.log.kcalOn', { date: formatDay(date) })}{' '}
            <span className="pp-stat pp-log__kcal">{formatNumber(day.data.totalCaloriesBurned ?? 0)}</span>
          </p>
          {(day.data.restingHeartRate != null || day.data.activeCalories != null) && (
            <p className="pp-muted pp-log__phone">
              <MobileOutlined aria-hidden="true" />{' '}
              {[
                day.data.restingHeartRate != null && t('member.log.restingHeartRate', { value: day.data.restingHeartRate }),
                day.data.activeCalories != null && t('member.log.activeCalories', { value: formatNumber(day.data.activeCalories) }),
              ]
                .filter(Boolean)
                .join(' · ')}
            </p>
          )}
          {!editable && <p className="pp-member-note">{t('member.log.readOnly')}</p>}
          {editable && chatExtras.length > 0 && <p className="pp-member-note">{t('member.log.fromChat', { values: chatExtras.join(', ') })}</p>}

          <LogSection id="steps" title={t('member.log.steps')}>
            <QuickStepper value={draft.steps} disabled={!editable} onChange={(steps) => setDraft({ ...draft, steps })} />
            {day.data.stepsFromPhone && draft.steps === day.data.steps && <FromPhone />}
          </LogSection>

          <LogSection id="sleep" title={t('member.log.sleep')}>
            <SleepPicker
              sleptAt={draft.sleptAt}
              wokeAt={draft.wokeAt}
              disabled={!editable}
              onChange={(next) => setDraft({ ...draft, ...next })}
            />
            {halfSleep && editable && <p className="pp-field__hint">{t('member.log.sleepBoth')}</p>}
            {day.data.sleepFromPhone && draft.sleptAt === toClock(day.data.sleepStart) && draft.wokeAt === toClock(day.data.sleepEnd) && <FromPhone />}
          </LogSection>

          <LogSection id="water" title={t('member.log.water')}>
            <WaterCounter value={draft.water} goal={goals.waterGoal} disabled={!editable} onChange={(water) => setDraft({ ...draft, water })} />
          </LogSection>

          <LogSection id="workouts" title={t('member.log.workouts')}>
            <Workouts date={date} day={day.data} editable={editable} onConsentRequired={askConsent} />
          </LogSection>

          <LogSection id="weight" title={t('member.log.weight')}>
            {weightOpen ? (
              <WeightInput last={lastWeight} saving={saveWeight.isPending} disabled={!online} error={weightError} onSave={(kg) => saveWeight.mutate(kg)} />
            ) : (
              <div className="pp-weight__collapsed">
                <span className="pp-muted">
                  {lastWeight?.weightKg != null
                    ? t('member.log.weightLast', {
                        value: formatNumber(lastWeight.weightKg, { maximumFractionDigits: 1 }),
                        date: formatDay(lastWeight.date),
                      })
                    : t('member.log.weightNone')}
                </span>
                {editable && (
                  <Button aria-expanded={false} onClick={() => setWeightOpen(true)}>
                    {t('member.log.addWeight')}
                  </Button>
                )}
              </div>
            )}
          </LogSection>

          {editable && (
            <StickyActionBar>
              <div className="pp-log__save">
                <FormAlert>{saveError.length > 0 && saveError.map((message) => <div key={message}>{message}</div>)}</FormAlert>
                <SaveButton
                  pulse
                  label={t('member.log.save')}
                  loading={save.isPending}
                  saved={saved}
                  disabled={!online || halfSleep}
                  onClick={() => save.mutate(draft)}
                />
              </div>
            </StickyActionBar>
          )}
        </>
      )}

      <ConsentSheet
        open={consentRetry !== null}
        onClose={() => setConsentRetry(null)}
        onEnabled={() => consentRetry?.()}
      />
    </div>
  );
};

export default LogPage;
