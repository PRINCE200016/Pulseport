import { App, Button } from 'antd';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Schemas } from '../../../api/http';
import { EmptyState, PageHeader, PageSkeleton, Section } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { StatusTag } from '../../../components/StatusTag';
import { toApiError } from '../../../api/errors';
import { formatDay } from '../../../utils/format';
import { meKeys, type MyMembershipDto } from '../api';
import { byDate, hhmm } from '../../staff/ClassesPage';
import '../member.css';

type Occurrence = Schemas['ClassOccurrenceDto'];
type Booking = Schemas['ClassBookingDto'];

/** /app/classes (M7.6): the next 7 days at the member's branches; book, join the waitlist or cancel. */
const ClassesPage = () => {
  const { t } = useTranslation();
  const { message } = App.useApp();
  const client = useQueryClient();
  const query = useQuery({ queryKey: ['me', 'classes'], queryFn: () => http.get<Occurrence[]>('/me/classes') });
  // Bookings inside a freeze are refused (D67), so those days offer no Book button
  const membership = useQuery({ queryKey: meKeys.membership, queryFn: () => http.get<MyMembershipDto>('/me/membership') });
  const { frozenFrom, frozenUntil } = membership.data ?? {};
  const frozenOn = (date?: string) => !!(date && frozenFrom && frozenUntil && date >= frozenFrom && date <= frozenUntil);
  const refresh = () => void client.invalidateQueries({ queryKey: ['me', 'classes'] });
  const fail = (error: unknown) => void message.error(toApiError(error).message ?? t('errors.generic'), 5);
  const book = useMutation({
    mutationFn: (o: Occurrence) => http.post<Booking>(`/me/classes/${o.classId}/book`, { date: o.date }),
    onSuccess: (b) => {
      void message.success(b.status === 'WAITLISTED' ? t('member.classes.waitlisted', { n: b.waitlistPosition }) : t('member.classes.booked'), 3);
      refresh();
    },
    onError: fail,
  });
  const cancel = useMutation({
    mutationFn: (bookingId: number) => http.post<Booking>(`/me/class-bookings/${bookingId}/cancel`),
    onSuccess: () => {
      void message.success(t('member.classes.cancelled'), 2.5);
      refresh();
    },
    onError: fail,
  });

  if (query.isLoading) return <PageSkeleton variant="detail" />;
  if (query.error) return <QueryError error={query.error} onRetry={() => void query.refetch()} />;
  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.classes.title')} subtitle={t('member.classes.subtitle')} />
      {!query.data?.length ? (
        <EmptyState title={t('member.classes.empty')} />
      ) : (
        byDate(query.data).map((g) => (
          <Section key={g.date} title={formatDay(g.date)} id={`pp-my-classes-${g.date}`}>
            <ul className="pp-class-list">
              {g.items.map((o) => {
                const full = (o.booked ?? 0) >= (o.capacity ?? 0);
                const frozen = !o.myBookingId && frozenOn(o.date);
                return (
                  <li key={`${o.classId}-${o.date}`} className="pp-member-card pp-class-card">
                    <div className="pp-class-card__time pp-stat">{hhmm(o.startTime)}</div>
                    <div className="pp-class-card__text">
                      <p className="pp-class-card__name">{o.name}</p>
                      <p className="pp-muted pp-class-card__meta">
                        {[o.trainerName, o.branchName, t('member.classes.minutes', { count: o.durationMinutes })].filter(Boolean).join(' · ')}
                      </p>
                      <p className="pp-class-card__spots">
                        {o.myStatus ? (
                          <StatusTag status={`CLASS_${o.myStatus}`} />
                        ) : frozen ? (
                          t('member.classes.frozenUntil', { date: formatDay(frozenUntil) })
                        ) : full ? t('member.classes.full') : t('member.classes.spots', { count: (o.capacity ?? 0) - (o.booked ?? 0) })}
                      </p>
                    </div>
                    <div className="pp-class-card__action">
                      {o.myBookingId ? (
                        o.canCancel && (
                          <Button loading={cancel.isPending && cancel.variables === o.myBookingId} onClick={() => cancel.mutate(o.myBookingId!)}>
                            {t('member.classes.cancel')}
                          </Button>
                        )
                      ) : (
                        <Button
                          type={full ? 'default' : 'primary'}
                          disabled={frozen}
                          loading={book.isPending && book.variables === o}
                          onClick={() => book.mutate(o)}
                        >
                          {full ? t('member.classes.joinWaitlist') : t('member.classes.book')}
                        </Button>
                      )}
                    </div>
                  </li>
                );
              })}
            </ul>
          </Section>
        ))
      )}
      <p className="pp-muted pp-class-note">{t('member.classes.rule')}</p>
    </div>
  );
};

export default ClassesPage;
