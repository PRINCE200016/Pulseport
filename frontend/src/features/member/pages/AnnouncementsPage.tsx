import { useTranslation } from 'react-i18next';
import { EmptyState, PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { formatDay } from '../../../utils/format';
import { useAnnouncements } from '../api';
import '../member.css';

/** Active announcements from the gym and the member's branch, newest first (Design.md 13.2.14). */
export const AnnouncementsPage = () => {
  const { t } = useTranslation();
  const list = useAnnouncements();
  const items = list.data?.items ?? [];
  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.announcements.title')} back="/app" />
      {list.isLoading ? (
        <PageSkeleton variant="list" />
      ) : list.error ? (
        <QueryError error={list.error} onRetry={() => void list.refetch()} />
      ) : items.length === 0 ? (
        <EmptyState title={t('member.announcements.empty')} />
      ) : (
        <ul className="pp-plain-list">
          {items.map((a) => (
            <li key={a.id} className="pp-member-card pp-announcement">
              <h2 className="pp-announcement__title">{a.title}</h2>
              <p className="pp-announcement__message">{a.message}</p>
              <p className="pp-announcement__date">{formatDay(a.createdAt)}</p>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
};

export default AnnouncementsPage;
