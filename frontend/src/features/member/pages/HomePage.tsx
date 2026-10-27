import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Button } from 'antd';
import { useTranslation } from 'react-i18next';
import { FireOutlined, MoonOutlined, NotificationOutlined } from '@ant-design/icons';
import { PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { FadeIn } from '../../../components/motion/motion';
import { Sheet } from '../../../components/Sheet';
import { formatDay, formatMinutes, formatNumber } from '../../../utils/format';
import { useQuery } from '@tanstack/react-query';
import { http } from '../../../api/http';
import { buddyNameOf, DEFAULT_GOALS, meKeys, useAnnouncements, useHome, useProfile, type ProgressDto } from '../api';
import { BuddyCard } from '../components/Buddy';
import { StreakTrace } from '../components/StreakTrace';
import { MetricChip, TodayPulse } from '../components/TodayPulse';
import { MembershipAlert, type RenewNudge } from '../components/MembershipAlert';
import { PunchCard } from '../components/PunchCard';
import { SetupBanner } from '../setup/SetupBanner';
import { FeatureTiles, MembershipEndedCard } from '../components/FeatureTiles';
import { ConsentCard } from '../components/Consent';
import { GlassIcon } from '../components/inputs';
import { InstallApp } from '../components/InstallApp';
import { useHomeInstallHint } from '../install';
import { readFlag, writeFlag } from '../storage';
import '../member.css';
import { HeroBanner } from '../../../components/brand/HeroBanner';

const greetingKey = (hour: number) => (hour < 12 ? 'morning' : hour < 17 ? 'afternoon' : 'evening');

/** Goals reached today, shown once per day in a small sheet (Design.md 5 "Goal hit"). */
const useGoalHitSheet = (date: string | undefined, hits: string[]) => {
  const [open, setOpen] = useState(false);
  const key = hits.join(',');
  useEffect(() => {
    if (!date || !key) return;
    const seen = readFlag('local', 'pp-goal-hit') ?? '';
    if (seen !== `${date}:${key}`) {
      writeFlag('local', 'pp-goal-hit', `${date}:${key}`);
      // after the ring fill and its Turmeric flash
      const timer = window.setTimeout(() => setOpen(true), 1100);
      return () => window.clearTimeout(timer);
    }
  }, [date, key]);
  return { open, close: () => setOpen(false) };
};

/** renewPlanName / renewPrice and contact on GET /me/home (D71) are newer than docs/openapi.json. */
const renewNudge = (home: object): RenewNudge => {
  const h = home as {
    membership?: { renewPlanName?: string | null; renewPrice?: number | null } | null;
    contact?: { phone?: string | null; whatsapp?: string | null } | null;
  };
  return {
    renewPlanName: h.membership?.renewPlanName ?? null,
    renewPrice: h.membership?.renewPrice ?? null,
    phone: h.contact?.phone ?? null,
    whatsapp: h.contact?.whatsapp ?? null,
  };
};

/** Member Home (Design.md 8.5): one call, the Today Pulse ring as the one bold element. */
export const HomePage = () => {
  const { t } = useTranslation();
  const home = useHome();
  const [consentDismissed, setConsentDismissed] = useState(false);
  const hint = useHomeInstallHint();
  const buddyName = buddyNameOf(useProfile().data);

  const data = home.data;
  const goals = data?.goals ?? DEFAULT_GOALS;
  const today = data?.today;
  const steps = today?.steps ?? 0;
  const sleep = today?.sleepMinutes ?? 0;
  const water = today?.waterGlasses ?? 0;
  const hits = [
    steps >= goals.stepGoal && 'steps',
    sleep >= goals.sleepGoalMinutes && 'sleep',
    water >= goals.waterGoal && 'water',
  ].filter(Boolean) as string[];
  const goalSheet = useGoalHitSheet(today?.logged ? data?.date : undefined, today?.logged ? hits : []);

  if (home.isLoading) return <PageSkeleton variant="memberHome" />;
  if (home.error || !data) return <QueryError error={home.error} onRetry={() => void home.refetch()} />;

  const firstName = (data.fullName ?? '').split(/\s+/)[0];
  const logged = !!today?.logged;
  const logToday = (
    <Link to="/app/log" className="pp-pulse-button pp-pressable">
      {t('member.home.logToday')}
    </Link>
  );

  return (
    <div className="pp-member-page pp-home">
      <HeroBanner photo="member" className="pp-home__hero">
        <header className="pp-home__head">
          <h1 className="pp-home__greeting">{t(`member.home.greeting.${greetingKey(new Date().getHours())}`, { name: firstName })}</h1>
          <p className="pp-home__date">{formatDay(data.date)}</p>
        </header>
      </HeroBanner>

      <SetupBanner />

      <PunchCard />

      {/* No running membership: one clear card first; otherwise the "ends soon" note (D63) */}
      {!data.membership?.state || data.membership.state === 'EXPIRED' ? (
        <MembershipEndedCard />
      ) : (
        data.membership.alert && (
          <MembershipAlert
            state={data.membership.state}
            daysLeft={data.membership.daysLeft}
            paidUntil={data.membership.paidUntil}
            nudge={renewNudge(data)}
          />
        )
      )}

      {data.healthDataConsent === false && !consentDismissed ? (
        <ConsentCard onDismiss={() => setConsentDismissed(true)} />
      ) : (
        <section className="pp-home__pulse" aria-label={t('member.home.todayLabel')}>
          <TodayPulse date={data.date} steps={steps} sleepMinutes={sleep} water={water} goals={goals} />
          {logged ? (
            <FadeIn className="pp-home__after">
              <div className="pp-chips">
                <MetricChip to="/app/log#sleep" icon={<MoonOutlined />} hit={hits.includes('sleep')}>
                  {t('member.home.chipSleep', { value: formatMinutes(sleep) })}
                </MetricChip>
                <MetricChip to="/app/log#water" icon={<GlassIcon filled />} hit={hits.includes('water')}>
                  {t('member.home.chipWater', { value: formatNumber(water), goal: formatNumber(goals.waterGoal) })}
                </MetricChip>
                <MetricChip to="/app/log#workouts" icon={<FireOutlined />}>
                  {t('member.home.chipKcal', { value: formatNumber(today?.caloriesBurned ?? 0) })}
                </MetricChip>
              </div>
              <p className="pp-home__workouts">
                {t('member.home.workoutsToday', { value: formatMinutes(today?.workoutMinutes ?? 0) })}
              </p>
              {logToday}
            </FadeIn>
          ) : (
            logToday
          )}
        </section>
      )}

      <FeatureTiles />

      {data.streak != null && <HomeStreak streak={data.streak} />}
      {data.buddyMessage && <BuddyCard message={data.buddyMessage} name={buddyName} />}
      <LatestAnnouncement />

      {hint.show && (
        <InstallApp>
          {(start) => (
            <div className="pp-member-card pp-install-hint">
              <p className="pp-install-hint__text">{t('member.install.hint')}</p>
              <div className="pp-install-hint__actions">
                <Button type="primary" onClick={start}>
                  {t('member.install.action')}
                </Button>
                <Button type="text" onClick={hint.dismiss}>
                  {t('member.consent.notNow')}
                </Button>
              </div>
            </div>
          )}
        </InstallApp>
      )}

      <Sheet open={goalSheet.open} onClose={goalSheet.close} title={t('member.goalHit.title')}>
        <ul className="pp-goal-hit">
          {hits.map((hit) => (
            <li key={hit}>{t(`member.goalHit.${hit}`)}</li>
          ))}
        </ul>
        <Button block size="large" type="primary" onClick={goalSheet.close}>
          {t('member.goalHit.close')}
        </Button>
      </Sheet>
    </div>
  );
};

/** The last 14 days come from the month progress (shared cache with Progress); the number shows at once. */
const HomeStreak = ({ streak }: { streak: number }) => {
  const progress = useQuery({
    queryKey: meKeys.progress('month'),
    queryFn: () => http.get<ProgressDto>('/me/progress', { range: 'month' }),
  });
  const days = progress.data?.days?.slice(-14).map((d) => !!d.logged);
  return <StreakTrace streak={streak} days={days} />;
};

/** Newest active announcement with a link to all of them; nothing when there is none. */
const LatestAnnouncement = () => {
  const { t } = useTranslation();
  const query = useAnnouncements();
  const latest = query.data?.items[0];
  if (!latest) return null;
  return (
    <section className="pp-member-card pp-announce-preview" aria-labelledby="pp-home-announce">
      <h2 id="pp-home-announce" className="pp-announce-preview__title">
        {latest.title}
      </h2>
      <p className="pp-announce-preview__message">{latest.message}</p>
      <Link to="/app/me/announcements" className="pp-announce-preview__link">
        {t('member.announcements.seeAll', { count: query.data?.totalItems ?? 1 })}
      </Link>
    </section>
  );
};

export default HomePage;
