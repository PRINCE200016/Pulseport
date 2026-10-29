import { Link, Navigate, useLocation } from 'react-router-dom';
import { ArrowRightOutlined, CheckOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import type { PunchVisit } from '../../api/attendance';
import { formatNumber, toDate } from '../../utils/format';
import { useHome } from '../member/api';
import { useGame, usePlans, workoutPlan, XP } from './game';
import { Pulsy } from './parts';

const CONFETTI: [string, string, string, number][] = [
  ['12%', '14%', '#F5B83D', 20],
  ['84%', '12%', '#22C55E', -25],
  ['18%', '58%', '#F97316', 40],
  ['88%', '44%', '#8B5CF6', 15],
  ['50%', '6%', '#38BDF8', -10],
  ['70%', '26%', '#F43F5E', 30],
];

/** /app/punched (v3): the reward moment right after a punch-in, then straight into today's workout. */
export const PunchedScreen = () => {
  const { t, i18n } = useTranslation();
  const visit = (useLocation().state as { visit?: PunchVisit } | null)?.visit;
  const home = useHome().data;
  const streak = useGame().data?.streakDays ?? home?.streak;
  const plan = workoutPlan(usePlans().data);
  if (!visit) return <Navigate to="/app" replace />;
  const time = visit.checkInAt
    ? new Intl.DateTimeFormat(i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN', { hour: 'numeric', minute: '2-digit' }).format(toDate(visit.checkInAt))
    : '';
  const workout = plan && plan.todayDay != null && !plan.doneToday ? plan.workout!.days[plan.todayDay]!.name : null;

  return (
    <div className="pp-app-success">
      {CONFETTI.map(([left, top, color, rotate], i) => (
        <span
          key={i}
          className="pp-app-cf"
          style={{
            left,
            top,
            background: color,
            rotate: `${rotate}deg`,
            animationDelay: `${i * 80}ms`,
          }}
          aria-hidden="true"
        />
      ))}
      <div className="pp-app-success__ok" aria-hidden="true">
        <CheckOutlined />
      </div>
      <h1>{t('app.punched.title')} 💪</h1>
      <p>
        {t('app.punched.where', {
          time,
          place: [home?.gymName, home?.branchName].filter(Boolean).join(' · '),
        })}
        <br />
        {t('app.punched.autoOut')}
      </p>
      <div className="pp-app-rewards">
        <div className="pp-app-rw">
          <b style={{ color: '#7C3AED' }}>+{XP.visit}</b>
          <small>XP</small>
        </div>
        {streak != null && (
          <div className="pp-app-rw">
            <b style={{ color: '#EA580C' }}>{formatNumber(streak)} 🔥</b>
            <small>{t('app.punched.streak')}</small>
          </div>
        )}
      </div>
      <div className="pp-app-bubble pp-app-bubble--card">
        <Pulsy size={40} mood="wow" />
        <p>{workout ? t('app.punched.ready', { name: workout }) : t('app.punched.cheer')}</p>
      </div>
      {workout ? (
        <Link to="/app/workout" className="pp-app-big">
          {t('app.punched.start', { name: workout })} <ArrowRightOutlined />
        </Link>
      ) : (
        <Link to="/app" className="pp-app-big">
          {t('app.punched.home')}
        </Link>
      )}
    </div>
  );
};
