import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { PageSkeleton } from '../../components/ui/Page';
import { QueryError } from '../../components/ui/state';
import { formatNumber } from '../../utils/format';
import { useBadges, type BadgeCode } from '../member/api';
import { levelProgress, rankKey, useGame, XP } from './game';
import { Radar } from './parts';
import { BodyBalanceCard } from '../workoutLog/BodyBalance';

const BADGE_EMOJI: Record<BadgeCode, string> = {
  FIRST_LOG: '📝',
  STREAK_3: '🔥',
  STREAK_7: '🔥',
  STREAK_30: '🏆',
  STEPS_10K: '👟',
  SLEEP_CHAMP_7: '😴',
  WORKOUT_20: '🏋️',
  COMEBACK: '💪',
};

/** Stats (v3): level card, the five stats as a radar, badges and how to earn XP. */
export const StatsScreen = () => {
  const { t } = useTranslation();
  const game = useGame();
  const badges = useBadges();
  if (game.isLoading) return <PageSkeleton variant="detail" />;
  if (game.error || !game.data) return <QueryError error={game.error} onRetry={() => void game.refetch()} />;
  const g = game.data;
  const level = g.level ?? 1;
  const s = g.stats ?? {};
  const stats = [
    { key: 'strength', value: s.strength ?? 0, color: '#F97316' },
    { key: 'stamina', value: s.stamina ?? 0, color: '#F43F5E' },
    { key: 'consistency', value: s.consistency ?? 0, color: '#22C55E' },
    { key: 'recovery', value: s.recovery ?? 0, color: '#8B5CF6' },
    { key: 'hydration', value: s.hydration ?? 0, color: '#38BDF8' },
  ].map((x) => ({
    ...x,
    value: Math.round(Math.min(100, Math.max(0, x.value))),
    label: t(`app.stats.${x.key}`),
  }));
  const weakest = [...stats].sort((a, b) => a.value - b.value)[0]!;
  const toNext = Math.max(0, (g.nextLevelXp ?? 0) - (g.xp ?? 0));
  const shelf = [
    ...(badges.data?.earned ?? []).map((b) => ({ ...b, earned: true })),
    ...(badges.data?.locked ?? []).map((b) => ({ ...b, earned: false })),
  ].slice(0, 4);

  return (
    <>
      <div className="pp-app-lt">
        <div>
          <small>{t('app.stats.kicker')}</small>
          <h1>{t('app.stats.title')}</h1>
        </div>
        <span className="pp-app-xp">{t('app.stats.week', { xp: formatNumber(g.weekXp ?? 0) })}</span>
      </div>

      <section className="pp-app-lvl" aria-label={t('app.stats.levelLabel', { level })}>
        <svg className="pp-app-lvl__shield" viewBox="0 0 84 96" aria-hidden="true">
          <path d="M42 4l36 12v28c0 24-16 40-36 48C22 84 6 68 6 44V16z" fill="rgba(255,255,255,.18)" stroke="rgba(255,255,255,.6)" strokeWidth={3} />
          <text x="42" y="60" textAnchor="middle" fontWeight={800} fontSize="34" fill="#fff">
            {level}
          </text>
        </svg>
        <small>{t('app.stats.level', { level })}</small>
        <h2>{t(rankKey(level))}</h2>
        <div
          className="pp-app-xpbar"
          role="progressbar"
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={Math.round(levelProgress(g) * 100)}
          aria-label={t('app.stats.xpBar')}
        >
          <div style={{ width: `${Math.round(levelProgress(g) * 100)}%` }} />
        </div>
        <p>
          {t('app.stats.toNext', {
            xp: formatNumber(g.xp ?? 0),
            next: formatNumber(g.nextLevelXp ?? 0),
            left: formatNumber(toNext),
            level: level + 1,
          })}
        </p>
      </section>

      <section className="pp-app-radar-card" aria-labelledby="pp-app-radar-title">
        <h2 id="pp-app-radar-title" className="pp-visually-hidden">
          {t('app.stats.radar')}
        </h2>
        <Radar stats={stats} />
        <ul className="pp-visually-hidden">
          {stats.map((x) => (
            <li key={x.key}>
              {x.label}: {x.value}
            </li>
          ))}
        </ul>
        <p>{t(`app.stats.tip.${weakest.key}`)}</p>
      </section>

      <BodyBalanceCard />

      <div className="pp-app-sh">
        <h2>{t('app.stats.badges')}</h2>
        <Link to="/app/me/badges">
          {t('app.stats.allBadges', {
            count: badges.data?.earned?.length ?? 0,
          })}
        </Link>
      </div>
      <ul className="pp-app-shelf">
        {shelf.map((b) => (
          <li key={b.code} className={`pp-app-medal${b.earned ? '' : ' pp-app-medal--lock'}`}>
            <span className="pp-app-medal__m" aria-hidden="true">
              {b.code ? BADGE_EMOJI[b.code] : '🏅'}
            </span>
            {b.title}
            {!b.earned && <span className="pp-visually-hidden">{t('app.stats.locked')}</span>}
          </li>
        ))}
      </ul>

      <section className="pp-app-card" aria-labelledby="pp-app-earn">
        <div className="pp-app-card__top">
          <h2 id="pp-app-earn">{t('app.stats.earnTitle')}</h2>
        </div>
        <ul className="pp-app-earn">
          {(Object.keys(XP) as (keyof typeof XP)[]).map((k) => (
            <li key={k}>
              <span>{t(`app.stats.earn.${k}`)}</span>
              <b>+{XP[k]} XP</b>
            </li>
          ))}
        </ul>
      </section>
    </>
  );
};
