import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Button } from 'antd';
import { useTranslation } from 'react-i18next';
import { FireOutlined, MoonOutlined } from '@ant-design/icons';
import { PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { FadeIn } from '../../../components/motion/motion';
import { Sheet } from '../../../components/Sheet';
import { formatDay, formatMinutes, formatNumber } from '../../../utils/format';
import { DEFAULT_GOALS, useHome } from '../api';
import { MetricChip, TodayPulse } from '../components/TodayPulse';
import { MembershipAlert } from '../components/MembershipAlert';
import { ConsentCard } from '../components/Consent';
import { GlassIcon } from '../components/inputs';
import { InstallApp } from '../components/InstallApp';
import { useHomeInstallHint } from '../install';
import { BuddyAvatar, BuddyCard } from '../components/Buddy';
import { readFlag, writeFlag } from '../storage';
import '../member.css';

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

/**
 * Pulsy greets the member once a day on the first Home open (D36): the day's message in a sheet,
 * then as the BuddyCard. A device flag keeps it to once a day; without storage it simply shows again.
 */
export const useBuddyGreeting = (date: string | undefined, message: string | null | undefined) => {
  const [open, setOpen] = useState(false);
  useEffect(() => {
    if (!date || !message || readFlag('local', 'pp-buddy-greeted') === date) return;
    writeFlag('local', 'pp-buddy-greeted', date);
    setOpen(true);
  }, [date, message]);
  return { open, close: () => setOpen(false) };
};

/** Member Home (Design.md 8.5): one call, the Today Pulse ring as the one bold element. */
export const HomePage = () => {
  const { t } = useTranslation();
  const home = useHome();
  const [consentDismissed, setConsentDismissed] = useState(false);
  const hint = useHomeInstallHint();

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
  const greeting = useBuddyGreeting(data?.date, data?.buddyMessage);
  const buddyName = data?.buddyName ?? 'Pulsy';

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
      <header className="pp-home__head">
        <h1 className="pp-home__greeting">{t(`member.home.greeting.${greetingKey(new Date().getHours())}`, { name: firstName })}</h1>
        <p className="pp-home__date">{formatDay(data.date)}</p>
      </header>

      {data.membership?.alert && (
        <MembershipAlert state={data.membership.state} daysLeft={data.membership.daysLeft} paidUntil={data.membership.paidUntil} />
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

      {data.buddyMessage && <BuddyCard name={buddyName} message={data.buddyMessage} />}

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

      <Sheet open={greeting.open} onClose={greeting.close} title={t('member.buddy.greetingTitle', { name: buddyName })}>
        <div className="pp-buddy-greeting">
          <FadeIn>
            <BuddyAvatar size="lg" />
          </FadeIn>
          <p className="pp-buddy-greeting__message">{data.buddyMessage}</p>
          <Button block size="large" type="primary" onClick={greeting.close}>
            {t('member.buddy.greetingClose')}
          </Button>
        </div>
      </Sheet>

      <Sheet open={goalSheet.open && !greeting.open} onClose={goalSheet.close} title={t('member.goalHit.title')}>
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

export default HomePage;
