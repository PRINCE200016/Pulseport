import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import {
  AimOutlined,
  CalendarOutlined,
  EnvironmentOutlined,
  GiftOutlined,
  IdcardOutlined,
  MobileOutlined,
  NotificationOutlined,
  ProfileOutlined,
  ScheduleOutlined,
  TrophyOutlined,
} from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../../api/http';
import { usePlanFeatures } from '../../../components/plans/features';
import { directionsUrl } from '../../../components/welcome/GymWelcome';
import { isNativeApp } from '../../../native/pulseHealth';
import { formatDay } from '../../../utils/format';
import { showsAttendance, useHome, useMyAttendance, useProfile } from '../api';
import '../member.css';

type MemberPlan = Schemas['MemberPlanDto'];

interface Tile {
  key: string;
  to?: string;
  href?: string;
  icon: ReactNode;
  title: string;
  description: string;
}

/** "Today: Push day" from the member's workout plan, when there is one. */
const useTodayWorkout = (enabled: boolean) => {
  const plans = useQuery({ queryKey: ['me', 'plans'], queryFn: () => http.get<MemberPlan[]>('/me/plans'), enabled });
  const workout = plans.data?.find((p) => p.kind === 'WORKOUT');
  return workout?.todayDay != null ? workout.workout?.days?.[workout.todayDay]?.name : undefined;
};

/**
 * Every feature the gym offers, as big tiles on Home with one plain line each (D63). Tiles for
 * features not in the gym's plan are left out.
 */
export const FeatureTiles = () => {
  const { t } = useTranslation();
  const features = usePlanFeatures();
  const profile = useProfile().data;
  const home = useHome().data;
  const attendance = useMyAttendance();
  const todayWorkout = useTodayWorkout(features.has('WORKOUT_PLANS'));

  if (features.loading) return null;
  const membership = home?.membership;
  const place = profile?.branchLocation;
  const directions = place
    ? directionsUrl({ gymName: profile?.gymName ?? '', address: place.address, latitude: place.latitude, longitude: place.longitude, mapUrl: place.mapUrl })
    : undefined;

  const tiles: (Tile | false)[] = [
    features.has('WORKOUT_PLANS') && {
      key: 'plan',
      to: '/app/plan',
      icon: <ProfileOutlined />,
      title: t('member.tiles.plan'),
      description: todayWorkout ? t('member.tiles.planToday', { day: todayWorkout }) : t('member.tiles.planHint'),
    },
    features.has('CLASSES') && { key: 'classes', to: '/app/classes', icon: <ScheduleOutlined />, title: t('member.tiles.classes'), description: t('member.tiles.classesHint') },
    {
      key: 'membership',
      to: '/app/me/membership',
      icon: <IdcardOutlined />,
      title: t('member.tiles.membership'),
      description: membership?.paidUntil ? t('member.tiles.membershipUntil', { date: formatDay(membership.paidUntil) }) : t('member.tiles.membershipHint'),
    },
    showsAttendance(attendance.data) && {
      key: 'attendance',
      to: '/app/me/attendance',
      icon: <CalendarOutlined />,
      title: t('member.tiles.attendance'),
      description: t('member.tiles.attendanceHint'),
    },
    features.has('REFERRALS') && { key: 'invite', to: '/app/me/invite', icon: <GiftOutlined />, title: t('member.tiles.invite'), description: t('member.tiles.inviteHint') },
    { key: 'goals', to: '/app/me/goals', icon: <AimOutlined />, title: t('member.tiles.goals'), description: t('member.tiles.goalsHint') },
    { key: 'badges', to: '/app/me/badges', icon: <TrophyOutlined />, title: t('member.tiles.badges'), description: t('member.tiles.badgesHint') },
    {
      key: 'announcements',
      to: '/app/me/announcements',
      icon: <NotificationOutlined />,
      title: t('member.tiles.announcements'),
      description: t('member.tiles.announcementsHint'),
    },
    !!directions && {
      key: 'directions',
      href: directions,
      icon: <EnvironmentOutlined />,
      title: t('member.tiles.directions'),
      description: t('member.tiles.directionsHint', { branch: profile?.branchName ?? profile?.gymName ?? '' }),
    },
    features.has('HEALTH_SYNC') &&
      isNativeApp() && {
        key: 'sync',
        to: '/app/me/settings',
        icon: <MobileOutlined />,
        title: t('member.tiles.sync'),
        description: t('member.tiles.syncHint'),
      },
  ];

  return (
    <section className="pp-feature-tiles" aria-labelledby="pp-feature-tiles-title">
      <h2 id="pp-feature-tiles-title" className="pp-feature-tiles__title">
        {t('member.tiles.title')}
      </h2>
      <ul className="pp-feature-tiles__grid">
        {tiles.filter((tile): tile is Tile => !!tile).map((tile) => {
          const body = (
            <>
              <span className="pp-feature-tile__icon" aria-hidden="true">
                {tile.icon}
              </span>
              <span className="pp-feature-tile__name">{tile.title}</span>
              <span className="pp-feature-tile__hint">{tile.description}</span>
            </>
          );
          return (
            <li key={tile.key}>
              {tile.href ? (
                <a href={tile.href} target="_blank" rel="noopener noreferrer" className="pp-feature-tile pp-pressable">
                  {body}
                </a>
              ) : (
                <Link to={tile.to!} className="pp-feature-tile pp-pressable">
                  {body}
                </Link>
              )}
            </li>
          );
        })}
      </ul>
    </section>
  );
};

/** Top of Home when the member has no running membership: one clear next step (D63). */
export const MembershipEndedCard = () => {
  const { t } = useTranslation();
  return (
    <section className="pp-member-card pp-ended" role="status" aria-labelledby="pp-ended-title">
      <h2 id="pp-ended-title" className="pp-ended__title">
        {t('member.ended.title')}
      </h2>
      <p className="pp-ended__body">{t('member.ended.body')}</p>
      <Link to="/app/me/membership" className="pp-text-link pp-pressable">
        {t('member.ended.see')}
      </Link>
    </section>
  );
};
