import { useTranslation } from 'react-i18next';
import { EmptyState, PageHeader, PageSkeleton } from '../../../components/ui/Page';
import { QueryError } from '../../../components/ui/state';
import { Stagger } from '../../../components/motion/motion';
import { formatDay } from '../../../utils/format';
import { useAnnouncements } from '../api';
import '../member.css';

/** Active announcements from the gym and the member's branch, newest first (13.2.14). */
export const AnnouncementsPage = () => {
  const { t } = useTranslation();
  const query = useAnnouncements();
  const items = query.data?.items ?? [];

  return (
    <div className="pp-member-page">
      <PageHeader title={t('member.announcements.title')} back="/app/me" />
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error ? (
        <QueryError error={query.error} onRetry={() => void query.refetch()} />
      ) : !items.length ? (
        <EmptyState title={t('member.announcements.empty')} />
      ) : (
        <Stagger as="ul" className="pp-announce-list">
          {items.map((a) => (
            <article key={a.id} className="pp-member-card pp-announce" aria-labelledby={`pp-announce-${a.id}`}>
              <h2 id={`pp-announce-${a.id}`} className="pp-announce__title">
                {a.title}
              </h2>
              <p className="pp-announce__message">{a.message}</p>
              <p className="pp-announce__date">{t('member.announcements.posted', { date: formatDay(a.createdAt) })}</p>
            </article>
          ))}
        </Stagger>
      )}
    </div>
  );
};

export default AnnouncementsPage;
