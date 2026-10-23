import { useTranslation } from 'react-i18next';
import './statusTag.css';

type Tone = 'success' | 'warning' | 'danger' | 'info' | 'muted';

/** Status codes, their colour token and outlined variant (Design.md 4.4). */
const TONES: Record<string, { tone: Tone; outlined?: boolean }> = {
  PENDING: { tone: 'warning' },
  ACTIVE: { tone: 'success' },
  GRACE: { tone: 'warning' },
  ON_HOLD: { tone: 'info' },
  BLOCKED: { tone: 'danger' },
  DELETION_SCHEDULED: { tone: 'danger', outlined: true },
  DELETED: { tone: 'muted' },
  REJECTED: { tone: 'danger' },
  INACTIVE: { tone: 'muted' },
  EXPIRED: { tone: 'muted' },
  CANCELLED: { tone: 'muted' },
  // Account deletion request decided and carried out (M6.2)
  DONE: { tone: 'muted' },
  // Enquiry pipeline (M7.2)
  NEW: { tone: 'info' },
  FOLLOW_UP: { tone: 'warning' },
  TRIAL: { tone: 'info', outlined: true },
  JOINED: { tone: 'success' },
  LOST: { tone: 'muted' },
  // Membership freeze (M7.4)
  FREEZE_RUNNING: { tone: 'info' },
  FREEZE_PLANNED: { tone: 'info', outlined: true },
  FREEZE_ENDED: { tone: 'muted' },
  // Class bookings (M7.6)
  CLASS_BOOKED: { tone: 'success' },
  CLASS_WAITLISTED: { tone: 'warning' },
  CLASS_ATTENDED: { tone: 'success', outlined: true },
  CLASS_NO_SHOW: { tone: 'muted' },
  // Member referrals (M7.8)
  REFERRAL_PENDING: { tone: 'warning' },
  REFERRAL_EARNED: { tone: 'info' },
  REFERRAL_REWARDED: { tone: 'success' },
  REFERRAL_NO_REWARD: { tone: 'muted' },
  // Staff attendance days (M7.9)
  STAFF_PRESENT: { tone: 'success' },
  STAFF_HALF_DAY: { tone: 'warning' },
  STAFF_PAID_LEAVE: { tone: 'info' },
  STAFF_UNPAID_LEAVE: { tone: 'muted' },
};

/** Sentence-case label with a status dot; never colour alone (Design.md 7.1, 10). */
export const StatusTag = ({ status }: { status: string }) => {
  const { t } = useTranslation();
  const { tone, outlined } = TONES[status] ?? { tone: 'muted' as Tone };
  return (
    <span className={`pp-status-tag pp-status-tag--${tone}${outlined ? ' pp-status-tag--outlined' : ''}`}>
      <span className="pp-status-tag__dot" aria-hidden="true" />
      {t(`statusNames.${status}`, { defaultValue: status })}
    </span>
  );
};
