import { useEffect, useState } from 'react';
import { LockOutlined, TrophyOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { m, EASE_OUT } from '../../../components/motion/motion';
import { formatDay, formatNumber } from '../../../utils/format';
import { useBadges, type BadgeCode } from '../api';
import { readFlag, writeFlag } from '../storage';
import '../member.css';

const SEEN_FLAG = 'pp-badges-seen';

/** Earned codes not seen on this device before; the list is then remembered. */
const useNewBadges = (earned: string[] | undefined) => {
  const [fresh, setFresh] = useState<string[]>([]);
  const key = earned?.join(',');
  useEffect(() => {
    if (key === undefined) return;
    const seen = (readFlag('local', SEEN_FLAG) ?? '').split(',');
    setFresh(key.split(',').filter((code) => code && !seen.includes(code)));
    writeFlag('local', SEEN_FLAG, key);
  }, [key]);
  return fresh;
};

interface BadgeTileProps {
  code: BadgeCode;
  earnedAt?: string;
  celebrate?: boolean;
}

/** Earned: Turmeric soft, icon, name, date. Locked: muted outline and how to earn (Design.md 7.2). */
export const BadgeTile = ({ code, earnedAt, celebrate }: BadgeTileProps) => {
  const { t } = useTranslation();
  const earned = earnedAt !== undefined;
  return (
    <m.li
      className={`pp-badge${earned ? ' pp-badge--earned' : ''}`}
      // A new badge pops once in Turmeric: transform and opacity only, 300 ms (Design.md 5)
      initial={celebrate ? { opacity: 0, scale: 0.9 } : false}
      animate={{ opacity: 1, scale: 1 }}
      transition={{ duration: 0.3, ease: EASE_OUT }}
    >
      <span className="pp-badge__icon" aria-hidden="true">
        {earned ? <TrophyOutlined /> : <LockOutlined />}
      </span>
      <span className="pp-badge__name">{t(`member.badges.codes.${code}.title`)}</span>
      <span className="pp-badge__detail">
        {earned ? t('member.badges.earnedOn', { date: formatDay(earnedAt) }) : t(`member.badges.codes.${code}.how`)}
      </span>
      {celebrate && <span className="pp-badge__new">{t('member.badges.new')}</span>}
    </m.li>
  );
};

/** Badges (Design.md 7.2 BadgeTile): streak numbers, then earned and locked tiles. */
export const BadgesPage = () => {
  const { t } = useTranslation();
  const badges = useBadges();
  const earned = badges.data?.earned ?? [];
  const fresh = useNewBadges(badges.data ? earned.map((b) => b.code ?? '') : undefined);

  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.badges.title')} back="/app/me" />
      {badges.isLoading ? (
        <PageSkeleton variant="detail" />
      ) : badges.error || !badges.data ? (
        <QueryError error={badges.error} onRetry={() => void badges.refetch()} />
      ) : (
        <>
          <ul className="pp-averages__list">
            <li>
              <span className="pp-stat pp-averages__value">{formatNumber(badges.data.currentStreak ?? 0)}</span> {t('member.badges.current')}
            </li>
            <li>
              <span className="pp-stat pp-averages__value">{formatNumber(badges.data.longestStreak ?? 0)}</span> {t('member.badges.longest')}
            </li>
          </ul>
          <p className="pp-visually-hidden" aria-live="polite">
            {fresh.length > 0 && t('member.badges.newAnnounce', { names: fresh.map((c) => t(`member.badges.codes.${c}.title`)).join(', ') })}
          </p>
          <ul className="pp-badge-grid" aria-label={t('member.badges.title')}>
            {earned.map((b) => (
              <BadgeTile key={b.code} code={b.code!} earnedAt={b.earnedAt ?? ''} celebrate={fresh.includes(b.code!)} />
            ))}
            {(badges.data.locked ?? []).map((b) => (
              <BadgeTile key={b.code} code={b.code!} />
            ))}
          </ul>
        </>
      )}
    </div>
  );
};

export default BadgesPage;
