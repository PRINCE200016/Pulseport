import { useTranslation } from 'react-i18next';
import { Button } from 'antd';
import { EmptyState, PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { useUrlState } from '../../../hooks/useUrlState';
import { formatDay, toDate } from '../../../utils/format';
import i18n from '../../../i18n/i18n';
import { showsAttendance, useMyAttendance } from '../api';
import '../member.css';

const time = (iso?: string) =>
  iso ? new Intl.DateTimeFormat(i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN', { hour: 'numeric', minute: '2-digit' }).format(toDate(iso)) : '';

/** Own gym visits, newest first; shown only while the branch records attendance (13.2.14). */
export const AttendancePage = () => {
  const { t } = useTranslation();
  const { page, set } = useUrlState([] as const);
  const query = useMyAttendance(page);
  const data = query.data;
  const visits = data?.visits;

  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.attendance.title')} back="/app/me" />
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : !showsAttendance(data) ? (
        <EmptyState title={t('member.attendance.off')} />
      ) : !visits?.items.length ? (
        <EmptyState title={t('member.attendance.empty')} />
      ) : (
        <>
          <ul className="pp-history" aria-label={t('member.attendance.title')}>
            {visits.items.map((v) => (
              <li key={v.id} className="pp-history__row">
                <span className="pp-history__text">
                  <span className="pp-history__plan">{formatDay(v.checkInAt)}</span>
                  <span className="pp-muted">{v.branchName}</span>
                </span>
                <span className="pp-stat pp-visit-time">
                  {v.checkOutAt
                    ? t('member.attendance.range', { from: time(v.checkInAt), to: time(v.checkOutAt) })
                    : t('member.attendance.in', { time: time(v.checkInAt) })}
                </span>
              </li>
            ))}
          </ul>
          {(page > 0 || page + 1 < (visits.totalPages ?? 0)) && (
            <div className="pp-pager">
              <Button disabled={page === 0} onClick={() => set({ page: page - 1 })}>
                {t('member.attendance.newer')}
              </Button>
              <Button disabled={page + 1 >= (visits.totalPages ?? 0)} onClick={() => set({ page: page + 1 })}>
                {t('member.attendance.older')}
              </Button>
            </div>
          )}
        </>
      )}
    </div>
  );
};

export default AttendancePage;
