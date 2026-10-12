import { Navigate } from 'react-router-dom';
import { Button } from 'antd';
import { useTranslation } from 'react-i18next';
import { EmptyState, PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { useUrlState } from '../../../hooks/useUrlState';
import i18n from '../../../i18n/i18n';
import { formatDay } from '../../../utils/format';
import { useAttendance } from '../api';
import '../member.css';

const time = (iso?: string) =>
  iso ? new Intl.DateTimeFormat(i18n.resolvedLanguage === 'hi' ? 'hi-IN' : 'en-IN', { hour: 'numeric', minute: '2-digit' }).format(new Date(iso)) : '';

/** My attendance (Design.md 13.2.14): gym visits, only while the branch has attendance on. */
export const AttendancePage = () => {
  const { t } = useTranslation();
  const { values, set } = useUrlState(['page'] as const);
  const page = Math.max(0, Number(values.page) || 0);
  const attendance = useAttendance(page);
  const visits = attendance.data?.visits;

  if (attendance.data && !attendance.data.attendanceEnabled) return <Navigate to="/app/me" replace />;

  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.attendance.title')} back="/app/me" />
      {attendance.isLoading ? (
        <PageSkeleton variant="list" />
      ) : attendance.error || !visits ? (
        <QueryError error={attendance.error} onRetry={() => void attendance.refetch()} />
      ) : (visits.items ?? []).length === 0 ? (
        <EmptyState title={t('member.attendance.empty')} />
      ) : (
        <>
          <ul className="pp-plain-list pp-visits">
            {visits.items!.map((v) => (
              <li key={v.id} className="pp-visit">
                <span className="pp-visit__day">{formatDay(v.checkInAt)}</span>
                <span className="pp-visit__time pp-stat">
                  {v.checkOutAt ? t('member.attendance.range', { from: time(v.checkInAt), to: time(v.checkOutAt) }) : time(v.checkInAt)}
                </span>
                <span className="pp-visit__branch">{v.branchName}</span>
              </li>
            ))}
          </ul>
          {(visits.totalPages ?? 0) > 1 && (
            <div className="pp-visits__pager">
              <Button disabled={page === 0} onClick={() => set({ page: page - 1 ? String(page - 1) : null })}>
                {t('member.attendance.newer')}
              </Button>
              <Button disabled={page + 1 >= (visits.totalPages ?? 0)} onClick={() => set({ page: String(page + 1) })}>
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
