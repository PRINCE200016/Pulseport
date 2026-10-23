import { App, Button } from 'antd';
import { CopyOutlined, ShareAltOutlined, WhatsAppOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../../api/http';
import { EmptyState, PageHeader, PageSkeleton, Section } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { StatusTag } from '../../../components/StatusTag';
import { formatDay, formatNumber } from '../../../utils/format';
import { whatsappLink } from '../../../utils/whatsapp';
import '../member.css';

type MyReferrals = Schemas['MyReferralsDto'];

/** /app/me/invite (M7.8): the member's code and join link to share, and the friends who used it. */
const InvitePage = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const query = useQuery({ queryKey: ['me', 'referrals'], queryFn: () => http.get<MyReferrals>('/me/referrals') });

  if (query.isLoading) return <PageSkeleton variant="detail" />;
  if (query.error || !query.data) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  const d = query.data;
  const reward = d.rewardDays ?? 0;
  const text = t('member.invite.shareText', { link: d.link, code: d.code });
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(d.link ?? d.code ?? '');
      void message.success(t('member.invite.copied'), 2);
    } catch {
      void message.info(d.link ?? d.code ?? '', 6);
    }
  };
  const share = async () => {
    try {
      await navigator.share({ title: t('member.invite.title'), text });
    } catch {
      // Closing the share sheet is fine
    }
  };
  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.invite.title')} subtitle={reward > 0 ? t('member.invite.reward', { count: reward }) : t('member.invite.noReward')} />
      <Section title={t('member.invite.yourCode')} id="pp-invite-code">
        <div className="pp-member-card pp-invite-card">
          <p className="pp-invite-card__code pp-stat" aria-label={t('member.invite.yourCode')}>
            {d.code}
          </p>
          <p className="pp-muted pp-invite-card__link">{d.link}</p>
          <div className="pp-invite-card__actions">
            <Button type="primary" size="large" icon={<WhatsAppOutlined />} href={whatsappLink('', text)} target="_blank" rel="noopener noreferrer">
              {t('member.invite.whatsapp')}
            </Button>
            {typeof navigator.share === 'function' && (
              <Button size="large" icon={<ShareAltOutlined />} onClick={() => void share()}>
                {t('member.invite.share')}
              </Button>
            )}
            <Button size="large" icon={<CopyOutlined />} onClick={() => void copy()}>
              {t('member.invite.copy')}
            </Button>
          </div>
        </div>
      </Section>
      <Section title={t('member.invite.friends')} id="pp-invite-friends">
        {(d.daysEarned ?? 0) > 0 && <p className="pp-invite-earned">{t('member.invite.earned', { count: d.daysEarned, value: formatNumber(d.daysEarned) })}</p>}
        {!d.referrals?.length ? (
          <EmptyState title={t('member.invite.empty')} description={t('member.invite.emptyHint')} />
        ) : (
          <ul className="pp-invite-list">
            {d.referrals.map((r, i) => (
              <li key={i} className="pp-member-card pp-invite-friend">
                <span className="pp-invite-friend__name">{r.friendName ?? t('member.invite.friend')}</span>
                <span className="pp-muted pp-invite-friend__meta">
                  {[formatDay(r.createdAt), r.status === 'REWARDED' ? t('member.invite.daysAdded', { count: r.rewardDays ?? 0 }) : null].filter(Boolean).join(' · ')}
                </span>
                <StatusTag status={`REFERRAL_${r.status}`} />
              </li>
            ))}
          </ul>
        )}
      </Section>
    </div>
  );
};

export default InvitePage;
