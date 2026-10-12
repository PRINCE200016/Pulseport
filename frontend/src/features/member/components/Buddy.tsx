import { useState, type ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { Button, InputNumber } from 'antd';
import { CommentOutlined, FireOutlined, MoonOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { FadeIn } from '../../../components/motion/motion';
import { formatMinutes, formatNumber } from '../../../utils/format';
import { GlassIcon } from './inputs';
import { inRange, PROPOSAL_RANGES, type BuddyProposal } from '../buddyApi';
import '../member.css';

/** The Buddy mark: a speech bubble (Design.md 7.2). */
export const BuddyAvatar = ({ size = 'md' }: { size?: 'md' | 'lg' }) => (
  <span className={`pp-buddy-avatar pp-buddy-avatar--${size}`} aria-hidden="true">
    <CommentOutlined />
  </span>
);

/** Home preview of today's Buddy message (Design.md 7.2 BuddyCard). */
export const BuddyCard = ({ name, message }: { name: string; message: string }) => {
  const { t } = useTranslation();
  return (
    <FadeIn>
      <section className="pp-member-card pp-buddy-card" aria-label={name}>
        <div className="pp-buddy-card__head">
          <BuddyAvatar />
          <span className="pp-buddy-card__name">{name}</span>
        </div>
        <p className="pp-buddy-card__message">{message}</p>
        <Link to="/app/buddy" className="pp-buddy-card__link pp-pressable">
          {t('member.buddy.chatWith', { name })}
        </Link>
      </section>
    </FadeIn>
  );
};

/** One chat message: member on the right in Harbour, buddy on the left on the surface (Design.md 7.2). */
export const ChatBubble = ({ from, children }: { from: 'MEMBER' | 'BUDDY'; children: ReactNode }) => (
  <div className={`pp-chat-row pp-chat-row--${from === 'MEMBER' ? 'member' : 'buddy'}`}>
    {from === 'BUDDY' && <BuddyAvatar />}
    <div className={`pp-bubble pp-bubble--${from === 'MEMBER' ? 'member' : 'buddy'}`}>{children}</div>
  </div>
);

/** "14 of 20 messages left today" (Design.md 7.2 UsageMeter). */
export const UsageMeter = ({ remaining, limit }: { remaining: number; limit: number }) => {
  const { t } = useTranslation();
  return (
    <p className={`pp-usage-meter${remaining === 0 ? ' pp-usage-meter--empty' : ''}`} aria-live="polite">
      {t('member.buddy.usage', { remaining: formatNumber(remaining), limit: formatNumber(limit) })}
    </p>
  );
};

interface ProposalCardProps {
  proposal: BuddyProposal;
  saving: boolean;
  onSave: (proposal: BuddyProposal) => void;
  onDismiss: () => void;
}

const Field = ({
  icon,
  label,
  value,
  unit,
  range,
  onChange,
}: {
  icon: ReactNode;
  label: string;
  value: number | null;
  unit: string;
  range: keyof typeof PROPOSAL_RANGES;
  onChange: (v: number | null) => void;
}) => {
  const invalid = !inRange(range, value) || value == null;
  return (
    <li className="pp-proposal__row">
      <span className="pp-proposal__icon" aria-hidden="true">
        {icon}
      </span>
      <label className="pp-proposal__label">
        <span>{label}</span>
        <InputNumber
          inputMode="numeric"
          size="middle"
          value={value}
          status={invalid ? 'error' : undefined}
          onChange={(v) => onChange(typeof v === 'number' ? v : null)}
          addonAfter={unit}
          aria-invalid={invalid}
          className="pp-proposal__input"
        />
      </label>
    </li>
  );
};

/**
 * The buddy's log proposal inside its bubble (Design.md 7.2 ProposalCard): each value editable, an
 * out-of-range value is outlined in danger and blocks Save log. Nothing is saved without Save log.
 */
export const ProposalCard = ({ proposal, saving, onSave, onDismiss }: ProposalCardProps) => {
  const { t } = useTranslation();
  const [draft, setDraft] = useState<BuddyProposal>(proposal);
  const set = (patch: Partial<BuddyProposal>) => setDraft((d) => ({ ...d, ...patch }));
  const workouts = draft.workouts ?? [];
  const valid =
    (draft.steps == null || inRange('steps', draft.steps)) &&
    (draft.sleepMinutes == null || inRange('sleepMinutes', draft.sleepMinutes)) &&
    (draft.waterGlasses == null || inRange('waterGlasses', draft.waterGlasses)) &&
    workouts.every((w) => inRange('minutes', w.minutes));
  const sleepHours = draft.sleepMinutes == null ? null : Math.round((draft.sleepMinutes / 60) * 10) / 10;

  return (
    <div className="pp-proposal">
      <p className="pp-proposal__title">{t('member.buddy.proposal.title')}</p>
      <ul className="pp-proposal__list">
        {proposal.steps != null && (
          <Field icon={<FireOutlined />} label={t('member.buddy.proposal.steps')} unit={t('member.buddy.proposal.stepsUnit')}
            value={draft.steps ?? null} range="steps" onChange={(v) => set({ steps: v ?? undefined })} />
        )}
        {proposal.sleepMinutes != null && (
          <li className="pp-proposal__row">
            <span className="pp-proposal__icon" aria-hidden="true">
              <MoonOutlined />
            </span>
            <label className="pp-proposal__label">
              <span>{t('member.buddy.proposal.sleep')}</span>
              <InputNumber
                inputMode="decimal"
                step={0.5}
                value={sleepHours}
                status={inRange('sleepMinutes', draft.sleepMinutes) ? undefined : 'error'}
                onChange={(v) => set({ sleepMinutes: typeof v === 'number' ? Math.round(v * 60) : undefined })}
                addonAfter={t('member.buddy.proposal.hoursUnit')}
                className="pp-proposal__input"
              />
            </label>
          </li>
        )}
        {proposal.waterGlasses != null && (
          <Field icon={<GlassIcon filled />} label={t('member.buddy.proposal.water')} unit={t('member.buddy.proposal.glassesUnit')}
            value={draft.waterGlasses ?? null} range="waterGlasses" onChange={(v) => set({ waterGlasses: v ?? undefined })} />
        )}
        {workouts.map((w, i) => (
          <Field
            key={`${w.workoutTypeId}-${i}`}
            icon={<FireOutlined />}
            label={w.name ?? ''}
            unit={t('member.buddy.proposal.minutesUnit')}
            value={w.minutes ?? null}
            range="minutes"
            onChange={(v) => set({ workouts: workouts.map((x, j) => (j === i ? { ...x, minutes: v ?? 0 } : x)) })}
          />
        ))}
      </ul>
      {workouts.length > 0 && (
        <p className="pp-proposal__hint pp-muted">
          {t('member.buddy.proposal.workoutTotal', { value: formatMinutes(workouts.reduce((s, w) => s + (w.minutes ?? 0), 0)) })}
        </p>
      )}
      <div className="pp-proposal__actions">
        <Button type="primary" loading={saving} disabled={!valid} onClick={() => onSave(draft)}>
          {t('member.buddy.proposal.save')}
        </Button>
        <Link to={`/app/log?date=${proposal.date}`} className="pp-proposal__link">
          {t('member.buddy.proposal.editInForm')}
        </Link>
        <Button type="text" onClick={onDismiss}>
          {t('member.consent.notNow')}
        </Button>
      </div>
    </div>
  );
};
