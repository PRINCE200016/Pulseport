import { useTranslation } from 'react-i18next';
import { formatDay } from '../../../utils/format';
import '../../../components/statusTag.css';

interface MembershipAlertProps {
  state?: 'ACTIVE' | 'EXPIRING' | 'EXPIRED';
  daysLeft?: number;
  paidUntil?: string;
}

/** Days-left warning at the top of Home only (Design.md 6.3, 7.2). */
export const MembershipAlert = ({ state, daysLeft, paidUntil }: MembershipAlertProps) => {
  const { t } = useTranslation();
  if (state !== 'EXPIRING' && state !== 'EXPIRED') return null;
  return (
    <div className={`pp-membership-alert pp-membership-alert--${state === 'EXPIRING' ? 'warning' : 'muted'}`} role="status">
      {state === 'EXPIRING'
        ? daysLeft === 0
          ? t('member.alert.endsToday')
          : t('member.alert.expiring', { count: daysLeft ?? 0, date: formatDay(paidUntil) })
        : t('member.alert.expired')}
    </div>
  );
};

/** Membership state as a tag; "Expiring" is member-only so it is not in the shared StatusTag map. */
export const MembershipStateTag = ({ state }: { state?: string }) => {
  const { t } = useTranslation();
  if (!state) return null;
  const tone = state === 'ACTIVE' ? 'success' : state === 'EXPIRING' ? 'warning' : 'muted';
  return (
    <span className={`pp-status-tag pp-status-tag--${tone}`}>
      <span className="pp-status-tag__dot" aria-hidden="true" />
      {t(`member.membershipState.${state}`)}
    </span>
  );
};
