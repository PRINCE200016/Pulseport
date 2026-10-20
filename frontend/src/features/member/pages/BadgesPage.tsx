import { useEffect, useMemo, type ReactNode } from 'react';
import { Link } from 'react-router-dom';
import {
  CheckCircleOutlined,
  FireOutlined,
  LockOutlined,
  MoonOutlined,
  RedoOutlined,
  ThunderboltOutlined,
  TrophyOutlined,
} from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { EmptyState, PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { m } from '../../../components/motion/motion';
import { formatDay, formatNumber } from '../../../utils/format';
import { useBadges, type BadgeCode } from '../api';
import { readFlag, writeFlag } from '../storage';
import '../member.css';

const ICONS: Record<BadgeCode, ReactNode> = {
  FIRST_LOG: <CheckCircleOutlined />,
  STREAK_3: <FireOutlined />,
  STREAK_7: <FireOutlined />,
  STREAK_30: <FireOutlined />,
  STEPS_10K: <ThunderboltOutlined />,
  SLEEP_CHAMP_7: <MoonOutlined />,
  WORKOUT_20: <TrophyOutlined />,
  COMEBACK: <RedoOutlined />,
};

const SEEN_KEY = 'pp-badges-seen';

interface BadgeTileProps {
  code: BadgeCode;
  earnedAt?: string;
  /** Earned since the last visit: the one celebratory moment of this screen (Design.md 5). */
  fresh?: boolean;
}

/** Earned: Turmeric-soft, icon, name, date. Locked: muted outline and how to earn it (Design.md 7.2). */
export const BadgeTile = ({ code, earnedAt, fresh }: BadgeTileProps) => {
  const { t } = useTranslation();
  const earned = !!earnedAt;
  return (
    <m.li
      className={`pp-badge-tile${earned ? ' pp-badge-tile--earned' : ''}`}
      initial={fresh ? { opacity: 0, scale: 0.96 } : false}
      animate={{ opacity: 1, scale: 1 }}
      transition={{ duration: 0.3, ease: [0.23, 1, 0.32, 1] }}
    >
      <span className="pp-badge-tile__icon" aria-hidden="true">
        {earned ? ICONS[code] : <LockOutlined />}
      </span>
      <span className="pp-badge-tile__name">{t(`member.badges.codes.${code}.title`)}</span>
      <span className="pp-badge-tile__detail">
        {earned ? t('member.badges.earnedOn', { date: formatDay(earnedAt) }) : t(`member.badges.codes.${code}.how`)}
      </span>
    </m.li>
  );
};

/** Badges (Design.md 8.7, 13.2.13): streak numbers, earned oldest first, then locked ones. */
export const BadgesPage = () => {
  const { t } = useTranslation();
  const query = useBadges();
  const data = query.data;
  const earned = useMemo(() => data?.earned ?? [], [data]);
  const locked = data?.locked ?? [];

  const seen = useMemo(() => new Set((readFlag('local', SEEN_KEY) ?? '').split(',').filter(Boolean)), []);
  const fresh = earned.filter((b) => b.code && !seen.has(b.code));
  useEffect(() => {
    if (earned.length) writeFlag('local', SEEN_KEY, earned.map((b) => b.code).join(','));
  }, [earned]);

  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.badges.title')} back="/app/me" />
      {query.isLoading ? (
        <PageSkeleton variant="detail" />
      ) : query.error || !data ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <>
          <dl className="pp-streak-stats">
            <div>
              <dt>{t('member.badges.current')}</dt>
              <dd className="pp-stat">{t('member.badges.daysValue', { count: data.currentStreak ?? 0, value: formatNumber(data.currentStreak ?? 0) })}</dd>
            </div>
            <div>
              <dt>{t('member.badges.longest')}</dt>
              <dd className="pp-stat">{t('member.badges.daysValue', { count: data.longestStreak ?? 0, value: formatNumber(data.longestStreak ?? 0) })}</dd>
            </div>
          </dl>

          {fresh.length > 0 && (
            <p className="pp-visually-hidden" role="status">
              {t('member.badges.newOnes', { names: fresh.map((b) => t(`member.badges.codes.${b.code}.title`)).join(', ') })}
            </p>
          )}

          <section className="pp-section" aria-labelledby="pp-badges-earned">
            <h2 id="pp-badges-earned" className="pp-section__title">
              {t('member.badges.earned', { count: earned.length })}
            </h2>
            {earned.length ? (
              <ul className="pp-badge-grid">
                {earned.map((b) => b.code && <BadgeTile key={b.code} code={b.code} earnedAt={b.earnedAt} fresh={fresh.includes(b)} />)}
              </ul>
            ) : (
              <EmptyState
                title={t('member.badges.none')}
                action={
                  <Link to="/app/log" className="pp-pulse-button pp-pressable">
                    {t('member.home.logToday')}
                  </Link>
                }
              />
            )}
          </section>

          {locked.length > 0 && (
            <section className="pp-section" aria-labelledby="pp-badges-locked">
              <h2 id="pp-badges-locked" className="pp-section__title">
                {t('member.badges.locked')}
              </h2>
              <ul className="pp-badge-grid">{locked.map((b) => b.code && <BadgeTile key={b.code} code={b.code} />)}</ul>
            </section>
          )}
        </>
      )}
    </div>
  );
};

export default BadgesPage;
