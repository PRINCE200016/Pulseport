import { useCallback } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { Segmented, Skeleton } from 'antd';
import { RightOutlined, TrophyOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http } from '../../../api/http';
import { QueryError } from '../../../components/ui/state';
import { useUrlState } from '../../../hooks/useUrlState';
import { formatDay, formatMinutes, formatNumber } from '../../../utils/format';
import { meKeys, type WeeklyRecapDto, type WeeklySummaryDto } from '../api';
import { ChatBubble } from './Buddy';

const WEEKS = ['current', 'last'] as const;

/**
 * The Buddy's text about last week (AI or template, written once per week by the backend). Nothing
 * while it loads or when it fails, so the numbers always stay in place (Design.md 1.5 partial state).
 */
const BuddyRecap = () => {
  const recap = useQuery({
    queryKey: meKeys.weeklyRecap,
    queryFn: () => http.get<WeeklyRecapDto>('/me/weekly-recap'),
    staleTime: 1000 * 60 * 60,
  });
  if (!recap.data?.content) return null;
  return (
    <ChatBubble from="BUDDY">
      <p className="pp-chat-bubble__text">{recap.data.content}</p>
    </ChatBubble>
  );
};

/** Weekly recap on Progress (13.2.13): Monday to Sunday, this week or last, in ?week=. */
export const WeeklySummary = () => {
  const { hash } = useLocation();
  // Opened from Me › Progress › Weekly recap (/app/progress#weekly): bring the recap into view
  const scrollHere = useCallback((el: HTMLElement | null) => {
    if (el && hash === '#weekly') el.scrollIntoView({ block: 'start' });
  }, [hash]);
  const { t } = useTranslation();
  const { values, set } = useUrlState(['week'] as const);
  const week = values.week === 'last' ? 'last' : 'current';
  const query = useQuery({
    queryKey: meKeys.weekly(week),
    queryFn: () => http.get<WeeklySummaryDto>('/me/weekly-summary', { week }),
    placeholderData: (previous) => previous,
  });
  const d = query.data;
  const logged = d?.loggedDays ?? 0;

  return (
    // id=weekly: Me › Progress › Weekly recap links straight here (D93)
    <section id="weekly" ref={scrollHere} className="pp-member-card pp-weekly" aria-labelledby="pp-weekly-title">
      <div className="pp-weekly__head">
        <h2 id="pp-weekly-title" className="pp-weekly__title">
          {t('member.weekly.title')}
        </h2>
        {d?.from && <span className="pp-muted pp-weekly__dates">{t('member.weekly.range', { from: formatDay(d.from), to: formatDay(d.to) })}</span>}
      </div>
      <Segmented
        block
        aria-label={t('member.weekly.title')}
        value={week}
        onChange={(next) => set({ week: next === 'current' ? null : String(next) })}
        options={WEEKS.map((w) => ({ value: w, label: t(`member.weekly.weeks.${w}`) }))}
      />
      {query.isLoading ? (
        <Skeleton active paragraph={{ rows: 3 }} title={false} />
      ) : query.error || !d ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : (
        <div aria-live="polite" className="pp-weekly__body">
          <p className="pp-weekly__days">
            <span className="pp-stat pp-weekly__number">{formatNumber(logged)}</span> {t('member.weekly.loggedDays', { count: 7 })}
          </p>
          {week === 'last' && logged > 0 && <BuddyRecap />}
          {logged === 0 ? (
            <p className="pp-muted">{t(`member.weekly.empty.${week}`)}</p>
          ) : (
            <ul className="pp-averages__list">
              <li>
                <span className="pp-stat pp-averages__value">{formatNumber(d.totalSteps)}</span> {t('member.weekly.steps')}
              </li>
              <li>
                <span className="pp-stat pp-averages__value">{formatNumber(d.workouts)}</span>{' '}
                {t('member.weekly.workouts', { count: d.workouts ?? 0, minutes: formatMinutes(d.workoutMinutes ?? 0) })}
              </li>
              <li>
                <span className="pp-stat pp-averages__value">{formatNumber(d.caloriesBurned)}</span> {t('member.weekly.kcal')}
              </li>
              <li>{t('member.weekly.goalSteps', { met: formatNumber(d.goalDays?.steps ?? 0), count: logged })}</li>
              <li>{t('member.weekly.goalSleep', { met: formatNumber(d.goalDays?.sleep ?? 0), count: logged })}</li>
            </ul>
          )}
        </div>
      )}
      <Link to="/app/me/badges" className="pp-hub-row pp-pressable pp-weekly__badges">
        <span className="pp-hub-row__icon" aria-hidden="true">
          <TrophyOutlined />
        </span>
        <span className="pp-hub-row__text">
          <span className="pp-hub-row__label">{t('member.badges.title')}</span>
          {d && (
            <span className="pp-hub-row__detail">
              {t('member.weekly.streaks', { current: formatNumber(d.currentStreak ?? 0), longest: formatNumber(d.longestStreak ?? 0) })}
            </span>
          )}
        </span>
        <RightOutlined className="pp-hub-row__chevron" aria-hidden="true" />
      </Link>
    </section>
  );
};
