import { useRef, useState, type ReactNode } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Button, InputNumber } from 'antd';
import { CheckOutlined, CommentOutlined, FireOutlined, MoonOutlined, ThunderboltOutlined } from '@ant-design/icons';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../../api/http';
import { toApiError } from '../../../api/errors';
import { toast } from '../../../app/navigation';
import { m, motionTokens } from '../../../components/motion/motion';
import { formatNumber, isoToday } from '../../../utils/format';
import { type BuddyLogProposal, type DayLogDto, type WorkoutDto } from '../api';
import { GlassIcon } from './inputs';
import { ConsentSheet } from './Consent';
import '../member.css';

/** The Buddy avatar: a speech-bubble mark on Pulse soft (Design.md 7.2 BuddyCard). */
export const BuddyMark = ({ size = 36 }: { size?: number }) => (
  <span className="pp-buddy-mark" style={{ width: size, height: size, fontSize: size / 2 }} aria-hidden="true">
    <CommentOutlined />
  </span>
);

/** Member on the right in Harbour, Buddy on the left with its mark (Design.md 7.2 ChatBubble). */
export const ChatBubble = ({ from, children, note }: { from: 'MEMBER' | 'BUDDY'; children: ReactNode; note?: ReactNode }) => (
  <div className={`pp-chat-row pp-chat-row--${from === 'MEMBER' ? 'member' : 'buddy'}`}>
    {from === 'BUDDY' && <BuddyMark size={32} />}
    <div className="pp-chat-bubble">
      {children}
      {note && <div className="pp-chat-bubble__note">{note}</div>}
    </div>
  </div>
);

/** Three dots while the Buddy writes; under reduced motion they stay still (MotionConfig). */
export const TypingBubble = ({ label }: { label: string }) => (
  <ChatBubble from="BUDDY">
    <span className="pp-typing" role="status" aria-label={label}>
      {[0, 1, 2].map((i) => (
        <m.span
          key={i}
          className="pp-typing__dot"
          animate={{ opacity: [0.3, 1, 0.3] }}
          transition={{ duration: 0.9, repeat: Infinity, delay: i * 0.15, ease: 'linear' }}
        />
      ))}
    </span>
  </ChatBubble>
);

/** "14 of 20 messages left today" above the chat input (Design.md 7.2 UsageMeter). */
export const UsageMeter = ({ remaining, limit }: { remaining: number; limit: number }) => {
  const { t } = useTranslation();
  return (
    <p className="pp-usage-meter" aria-live="polite">
      {t('member.buddy.usage', { remaining: formatNumber(remaining), limit: formatNumber(limit) })}
    </p>
  );
};

/** Home preview of today's Buddy message (Design.md 7.2 BuddyCard). */
export const BuddyCard = ({ message, name }: { message: string; name: string }) => {
  const { t } = useTranslation();
  return (
    <section className="pp-member-card pp-buddy-card" aria-labelledby="pp-buddy-card-name">
      <div className="pp-buddy-card__head">
        <BuddyMark />
        <h2 id="pp-buddy-card-name" className="pp-buddy-card__name">
          {name}
        </h2>
      </div>
      <p className="pp-buddy-card__message">{message}</p>
      <Link to="/app/buddy" className="pp-text-link pp-pressable">
        {t('member.buddy.chatWith', { name })}
      </Link>
    </section>
  );
};

// Same limits as the log endpoints (DailyLogRequest, WorkoutRequest)
interface ProposalValues {
  steps: number | null;
  sleepHours: number | null;
  water: number | null;
  workouts: { workoutTypeId?: number; name?: string; minutes: number | null }[];
}
const isInt = (v: number | null) => v === null || Number.isInteger(v);
export const proposalErrors = (v: ProposalValues) => ({
  steps: !isInt(v.steps) || (v.steps !== null && (v.steps < 0 || v.steps > 100000)),
  sleep: v.sleepHours !== null && (v.sleepHours < 0 || v.sleepHours > 24),
  water: !isInt(v.water) || (v.water !== null && (v.water < 0 || v.water > 30)),
  workouts: v.workouts.map((w) => w.minutes === null || !Number.isInteger(w.minutes) || w.minutes < 1 || w.minutes > 600),
});

const valuesFrom = (p: BuddyLogProposal): ProposalValues => ({
  steps: p.steps ?? null,
  sleepHours: p.sleepMinutes != null ? Math.round((p.sleepMinutes / 60) * 100) / 100 : null,
  water: p.waterGlasses ?? null,
  workouts: (p.workouts ?? []).map((w) => ({ workoutTypeId: w.workoutTypeId, name: w.name, minutes: w.minutes ?? null })),
});

/** Back to the proposal shape, for "Edit in form" (the Log screen reads it from navigation state). */
const toProposal = (date: string, v: ProposalValues): BuddyLogProposal => ({
  date,
  steps: v.steps ?? undefined,
  sleepMinutes: v.sleepHours !== null ? Math.round(v.sleepHours * 60) : undefined,
  waterGlasses: v.water ?? undefined,
  workouts: v.workouts.map((w) => ({ workoutTypeId: w.workoutTypeId, name: w.name, minutes: w.minutes ?? undefined })),
});

const ProposalRow = ({
  icon,
  label,
  unit,
  value,
  invalid,
  step = 1,
  onChange,
}: {
  icon: ReactNode;
  label: string;
  unit: string;
  value: number | null;
  invalid: boolean;
  step?: number;
  onChange: (v: number | null) => void;
}) => (
  <li className="pp-proposal__row">
    <span className="pp-proposal__icon" aria-hidden="true">
      {icon}
    </span>
    <span className="pp-proposal__label">{label}</span>
    <InputNumber
      className="pp-proposal__input"
      // no min/max: an out-of-range value stays visible with a danger outline instead of being clamped
      value={value}
      step={step}
      inputMode="decimal"
      status={invalid ? 'error' : undefined}
      aria-label={label}
      aria-invalid={invalid}
      suffix={unit}
      onChange={(v) => onChange(typeof v === 'number' ? v : null)}
    />
  </li>
);

/**
 * Buddy log proposal inside the Buddy bubble (Design.md 7.2 ProposalCard). Nothing is saved until
 * Save log, which calls the normal log endpoints: the daily log PUT (merged with the day's current
 * values, since the PUT replaces steps, sleep and water) and one workout POST per workout.
 */
export const ProposalCard = ({ proposal }: { proposal: BuddyLogProposal }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const client = useQueryClient();
  const date = proposal.date ?? isoToday();
  const [values, setValues] = useState(() => valuesFrom(proposal));
  const [state, setState] = useState<'open' | 'saved' | 'dismissed'>('open');
  const [consentRetry, setConsentRetry] = useState(false);
  // What already reached the server, so a retry after a failure never saves a workout twice
  const done = useRef({ day: false, workouts: 0 });

  const errors = proposalErrors(values);
  const invalid = errors.steps || errors.sleep || errors.water || errors.workouts.some(Boolean);
  const hasDay = values.steps !== null || values.sleepHours !== null || values.water !== null;
  const empty = !hasDay && values.workouts.length === 0;

  const save = useMutation({
    mutationFn: async (v: ProposalValues) => {
      let reaction: string | undefined;
      if (hasDay && !done.current.day) {
        const day = await http.get<DayLogDto>('/me/logs/daily', { date });
        const keepSleep = day.sleepStart && day.sleepEnd ? { sleepStart: day.sleepStart, sleepEnd: day.sleepEnd } : { sleepMinutes: day.sleepMinutes ?? null };
        const saved = await http.put<DayLogDto>(`/me/logs/daily/${date}`, {
          steps: v.steps ?? day.steps ?? null,
          ...(v.sleepHours !== null ? { sleepMinutes: Math.round(v.sleepHours * 60) } : keepSleep),
          waterGlasses: v.water ?? day.waterGlasses ?? null,
          // The PUT replaces the whole day: keep the mood logged in the app (D88)
          mood: day.mood ?? null,
        });
        done.current.day = true;
        reaction = saved.buddyReaction;
      }
      for (const w of v.workouts.slice(done.current.workouts)) {
        const saved = await http.post<WorkoutDto>('/me/workouts', { date, workoutTypeId: w.workoutTypeId, durationMinutes: w.minutes });
        done.current.workouts += 1;
        reaction = saved.buddyReaction ?? reaction;
      }
      return reaction;
    },
    onSuccess: (reaction) => {
      setState('saved');
      void client.invalidateQueries({ predicate: (q) => q.queryKey[0] === 'me' && q.queryKey[1] !== 'buddy' });
      toast.success(reaction || t('member.log.saved'));
    },
    onError: (error) => {
      const apiError = toApiError(error);
      if (apiError.code === 'CONSENT_REQUIRED') return setConsentRetry(true);
      toast.error(apiError.fieldErrors[0]?.message ?? apiError.message ?? t('errors.generic'));
    },
  });

  if (state === 'dismissed') return null;
  if (state === 'saved') {
    return (
      <p className="pp-proposal__saved" role="status">
        <CheckOutlined aria-hidden="true" /> {t('member.buddy.proposal.saved')}
      </p>
    );
  }

  return (
    <m.div className="pp-proposal" initial={{ opacity: 0, y: 4 }} animate={{ opacity: 1, y: 0 }} transition={motionTokens.base}>
      <p className="pp-proposal__title">{t('member.buddy.proposal.title')}</p>
      <ul className="pp-proposal__list">
        {proposal.steps != null && (
          <ProposalRow
            icon={<ThunderboltOutlined />}
            label={t('member.log.steps')}
            unit={t('member.buddy.proposal.stepsUnit')}
            value={values.steps}
            invalid={errors.steps}
            step={500}
            onChange={(steps) => setValues({ ...values, steps })}
          />
        )}
        {proposal.sleepMinutes != null && (
          <ProposalRow
            icon={<MoonOutlined />}
            label={t('member.log.sleep')}
            unit={t('member.buddy.proposal.hoursUnit')}
            value={values.sleepHours}
            invalid={errors.sleep}
            step={0.25}
            onChange={(sleepHours) => setValues({ ...values, sleepHours })}
          />
        )}
        {proposal.waterGlasses != null && (
          <ProposalRow
            icon={<GlassIcon filled />}
            label={t('member.log.water')}
            unit={t('member.buddy.proposal.glassesUnit')}
            value={values.water}
            invalid={errors.water}
            onChange={(water) => setValues({ ...values, water })}
          />
        )}
        {values.workouts.map((w, i) => (
          <ProposalRow
            key={i}
            icon={<FireOutlined />}
            label={w.name ?? t('member.log.workouts')}
            unit={t('member.buddy.proposal.minutesUnit')}
            value={w.minutes}
            invalid={errors.workouts[i]!}
            step={5}
            onChange={(minutes) => setValues({ ...values, workouts: values.workouts.map((x, j) => (j === i ? { ...x, minutes } : x)) })}
          />
        ))}
      </ul>
      {invalid && (
        <p className="pp-field__error" role="alert">
          {t('member.buddy.proposal.outOfRange')}
        </p>
      )}
      <div className="pp-proposal__actions">
        <Button type="primary" loading={save.isPending} disabled={invalid || empty} onClick={() => save.mutate(values)}>
          {t('member.log.save')}
        </Button>
        <Button type="text" onClick={() => navigate(`/app/log?date=${date}`, { state: { proposal: toProposal(date, values) } })}>
          {t('member.buddy.proposal.edit')}
        </Button>
        <Button type="text" onClick={() => setState('dismissed')}>
          {t('member.consent.notNow')}
        </Button>
      </div>
      <ConsentSheet open={consentRetry} onClose={() => setConsentRetry(false)} onEnabled={() => save.mutate(values)} />
    </m.div>
  );
};
