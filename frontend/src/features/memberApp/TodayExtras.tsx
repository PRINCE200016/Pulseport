import { Link } from 'react-router-dom';
import { App, Button } from 'antd';
import { CheckOutlined, ScheduleOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { usePlanFeatures } from '../../components/plans/features';
import { formatDay } from '../../utils/format';
import { meKeys, type HomeDto, type WeeklyRecapDto } from '../member/api';
import { MembershipAlert } from '../member/components/MembershipAlert';
import { Pulsy } from './parts';

type Occurrence = Schemas['ClassOccurrenceDto'];
type Booking = Schemas['ClassBookingDto'];

/** The renewal nudge 7 days before the end (#10, D71), as on the classic Home. */
export const RenewalNudge = ({ home }: { home: HomeDto }) => {
  const m = home.membership;
  if (!m?.alert || !m.state || m.state === 'EXPIRED') return null;
  return (
    <MembershipAlert
      state={m.state}
      daysLeft={m.daysLeft}
      paidUntil={m.paidUntil}
      nudge={{ renewPlanName: m.renewPlanName ?? null, renewPrice: m.renewPrice ?? null, phone: home.contact?.phone ?? null, whatsapp: home.contact?.whatsapp ?? null }}
    />
  );
};

const startsAt = (o: Occurrence) => new Date(`${o.date}T${(o.startTime ?? '00:00').slice(0, 5)}:00`).getTime();

/** "Next class" (D93): the next class at the member's branch with Book in one tap, and all classes. */
export const NextClass = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const features = usePlanFeatures();
  const enabled = !features.loading && features.has('CLASSES');
  const classes = useQuery({ queryKey: ['me', 'classes'], queryFn: () => http.get<Occurrence[]>('/me/classes'), enabled });
  const book = useMutation({
    mutationFn: (o: Occurrence) => http.post<Booking>(`/me/classes/${o.classId}/book`, { date: o.date }),
    onSuccess: (b) => {
      void message.success(b.status === 'WAITLISTED' ? t('member.classes.waitlisted', { n: b.waitlistPosition }) : t('member.classes.booked'), 3);
      void client.invalidateQueries({ queryKey: ['me', 'classes'] });
    },
    onError: (error) => void message.error(toApiError(error).message ?? t('errors.generic'), 5),
  });
  if (!enabled || !classes.data?.length) return null;
  const now = Date.now();
  const next = [...classes.data].filter((o) => startsAt(o) >= now).sort((a, b) => startsAt(a) - startsAt(b))[0];
  if (!next) return null;
  const booked = !!next.myBookingId && next.myStatus !== 'CANCELLED';
  const full = (next.booked ?? 0) >= (next.capacity ?? 0);
  return (
    <section className="pp-app-card" aria-labelledby="pp-app-next-class">
      <div className="pp-app-card__top">
        <span className="pp-app-ic pp-app-ic--weight" aria-hidden="true">
          <ScheduleOutlined />
        </span>
        <h2 id="pp-app-next-class">{t('app.today.nextClass')}</h2>
        <Link to="/app/classes" className="pp-app-link">
          {t('app.today.allClasses')}
        </Link>
      </div>
      <div className="pp-app-row">
        <div>
          <b className="pp-app-row__title">{next.name}</b>
          <small>
            {formatDay(next.date)} · {(next.startTime ?? '').slice(0, 5)}
            {next.trainerName ? ` · ${next.trainerName}` : ''}
          </small>
          <small>{t('app.today.seats', { booked: next.booked ?? 0, capacity: next.capacity ?? 0 })}</small>
        </div>
        {booked ? (
          <span className="pp-app-xp pp-app-xp--ok">
            <CheckOutlined /> {next.myStatus === 'WAITLISTED' ? t('app.today.waitlisted') : t('app.today.booked')}
          </span>
        ) : (
          <Button type="primary" size="large" loading={book.isPending} onClick={() => book.mutate(next)}>
            {full ? t('app.today.joinWaitlist') : t('app.today.book')}
          </Button>
        )}
      </div>
    </section>
  );
};

/** Pulsy's weekly recap (13.2.13) as a card on Today when there is one; opens the full recap. */
export const WeeklyRecapCard = () => {
  const { t } = useTranslation();
  const recap = useQuery({ queryKey: meKeys.weeklyRecap, queryFn: () => http.get<WeeklyRecapDto>('/me/weekly-recap'), staleTime: 1000 * 60 * 60 });
  if (!recap.data?.content) return null;
  return (
    <Link to="/app/progress#weekly" className="pp-app-card pp-app-recap">
      <div className="pp-app-card__top">
        <Pulsy size={36} />
        <h2>{t('app.today.recap')}</h2>
        <span className="pp-app-link">{t('app.today.read')}</span>
      </div>
      <p className="pp-app-recap__text">{recap.data.content}</p>
    </Link>
  );
};
