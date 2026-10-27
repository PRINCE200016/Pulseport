import { useTranslation } from 'react-i18next';
import { PhoneOutlined, WhatsAppOutlined } from '@ant-design/icons';
import { formatCurrency, formatDay } from '../../../utils/format';
import '../../../components/statusTag.css';

/** The renewal on offer and how to reach the gym (#10, D71); null fields are hidden. */
export interface RenewNudge {
  renewPlanName?: string | null;
  renewPrice?: number | null;
  phone?: string | null;
  whatsapp?: string | null;
}

interface MembershipAlertProps {
  state?: 'ACTIVE' | 'EXPIRING' | 'EXPIRED';
  daysLeft?: number;
  paidUntil?: string;
  nudge?: RenewNudge;
}

/**
 * Days-left warning at the top of Home only (Design.md 6.3, 7.2). Ending within 7 days it nudges:
 * the price to renew the same plan and Call / WhatsApp to the gym. Renewal itself is at the gym.
 */
export const MembershipAlert = ({ state, daysLeft, paidUntil, nudge }: MembershipAlertProps) => {
  const { t } = useTranslation();
  if (state !== 'EXPIRING' && state !== 'EXPIRED') return null;
  const offer = nudge?.renewPlanName && nudge.renewPrice != null;
  const whatsappText = t('member.alert.whatsappText', { plan: nudge?.renewPlanName ?? '' });
  return (
    <div className={`pp-membership-alert pp-membership-alert--${state === 'EXPIRING' ? 'warning' : 'muted'}`} role="status">
      <p className="pp-flush">
        {state === 'EXPIRING'
          ? daysLeft === 0
            ? t('member.alert.endsToday')
            : t('member.alert.expiring', { count: daysLeft ?? 0, date: formatDay(paidUntil) })
          : t('member.alert.expired')}
      </p>
      {state === 'EXPIRING' && offer && (
        <p className="pp-renew-nudge__offer">{t('member.alert.renewFor', { plan: nudge.renewPlanName, price: formatCurrency(nudge.renewPrice) })}</p>
      )}
      {state === 'EXPIRING' && (nudge?.phone || nudge?.whatsapp) && (
        <div className="pp-renew-nudge__actions">
          {nudge.phone && (
            <a className="pp-button-link pp-pressable" href={`tel:+91${nudge.phone}`}>
              <PhoneOutlined aria-hidden="true" /> {t('member.alert.call')}
            </a>
          )}
          {nudge.whatsapp && (
            <a
              className="pp-button-link pp-pressable"
              href={`https://wa.me/91${nudge.whatsapp}?text=${encodeURIComponent(whatsappText)}`}
              target="_blank"
              rel="noopener noreferrer"
            >
              <WhatsAppOutlined aria-hidden="true" /> {t('member.alert.whatsapp')}
            </a>
          )}
        </div>
      )}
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
