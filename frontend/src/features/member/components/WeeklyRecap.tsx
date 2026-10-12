import { useQuery } from '@tanstack/react-query';
import { Skeleton } from 'antd';
import { useTranslation } from 'react-i18next';
import { http } from '../../../api/http';
import { formatDay, formatMinutes, formatNumber } from '../../../utils/format';
import { meKeys, type WeeklyRecapDto, type WeeklySummaryDto } from '../api';
import { ChatBubble } from './Buddy';
import '../member.css';

/**
 * Last week's recap: the Buddy text (AI or template, written once per week by the backend) in a
 * Buddy bubble, with the week's numbers. Hidden for a week without logs; a failed recap leaves the
 * numbers in place (Design.md 1.5 partial state).
 */
export const WeeklyRecap = () => {
  const { t } = useTranslation();
  const summary = useQuery({
    queryKey: meKeys.weeklySummary('last'),
    queryFn: () => http.get<WeeklySummaryDto>('/me/weekly-summary', { week: 'last' }),
  });
  const recap = useQuery({
    queryKey: meKeys.weeklyRecap,
    queryFn: () => http.get<WeeklyRecapDto>('/me/weekly-recap'),
    staleTime: 1000 * 60 * 60,
  });
  const s = summary.data;
  if (!s || !s.loggedDays) return null;

  return (
    <section className="pp-member-card pp-recap" aria-labelledby="pp-recap-title">
      <h2 id="pp-recap-title" className="pp-member-card__title">
        {t('member.recap.title')}
      </h2>
      <p className="pp-muted">{t('member.recap.period', { from: formatDay(s.from), to: formatDay(s.to) })}</p>
      {recap.isLoading ? (
        <Skeleton active paragraph={{ rows: 2 }} title={false} />
      ) : (
        recap.data?.content && (
          <ChatBubble from="BUDDY">
            <p className="pp-chat-bubble__text">{recap.data.content}</p>
          </ChatBubble>
        )
      )}
      <ul className="pp-averages__list">
        <li>
          <span className="pp-stat pp-averages__value">{formatNumber(s.loggedDays)}</span> {t('member.recap.loggedDays', { count: s.loggedDays })}
        </li>
        <li>
          <span className="pp-stat pp-averages__value">{formatNumber(s.totalSteps ?? 0)}</span> {t('member.recap.steps')}
        </li>
        <li>
          <span className="pp-stat pp-averages__value">{formatNumber(s.workouts ?? 0)}</span> {t('member.recap.workouts', { count: s.workouts ?? 0 })}
        </li>
        <li>
          <span className="pp-stat pp-averages__value">{formatMinutes(s.workoutMinutes ?? 0)}</span> {t('member.recap.workoutTime')}
        </li>
        <li>
          <span className="pp-stat pp-averages__value">{formatNumber(s.caloriesBurned ?? 0)}</span> {t('member.progress.avgKcal')}
        </li>
      </ul>
    </section>
  );
};
