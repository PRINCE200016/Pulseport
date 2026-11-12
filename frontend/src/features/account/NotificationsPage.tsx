import { useState, type ReactNode } from 'react';
import { useNavigate } from 'react-router-dom';
import { Button, Segmented } from 'antd';
import {
  BellOutlined,
  CalendarOutlined,
  CheckCircleOutlined,
  ClockCircleOutlined,
  CloseCircleOutlined,
  DeleteOutlined,
  InfoCircleOutlined,
  UserAddOutlined, FileTextOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { http, type Page, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import { useUrlState } from '../../hooks/useUrlState';
import { homeFor, useAuthStore, type UserRole } from '../../store/authStore';
import { formatDateTime, formatRelative } from '../../utils/format';
import { unreadCountKey } from '../../components/NotificationBell';
import { EmptyState, PageHeader, PageSkeleton } from '../../components/ui/Page';
import { QueryError, usePagedQuery } from '../../components/ui/state';
import { Stagger } from '../../components/motion/motion';
import './account-screens.css';

// REPORT_READY and refKey (D97) are newer than the generated API types
type Notification = Omit<Schemas['NotificationDto'], 'type'> & { refKey?: string | null; type?: Schemas['NotificationDto']['type'] | 'REPORT_READY' };
type NotificationType = NonNullable<Notification['type']>;

const ICONS: Partial<Record<NotificationType, ReactNode>> = {
  GYM_APPROVED: <CheckCircleOutlined />,
  MEMBER_APPROVED: <CheckCircleOutlined />,
  GYM_REJECTED: <CloseCircleOutlined />,
  MEMBER_REJECTED: <CloseCircleOutlined />,
  GYM_STATUS_CHANGED: <InfoCircleOutlined />,
  GYM_SUBSCRIPTION_EXPIRY: <CalendarOutlined />,
  NEW_REGISTRATION: <UserAddOutlined />,
  MEMBERSHIP_EXPIRY: <ClockCircleOutlined />,
  MEMBERSHIP_EXPIRED: <ClockCircleOutlined />,
  ACCOUNT_DELETION_REQUESTED: <DeleteOutlined />,
  ACCOUNT_DELETION_REJECTED: <CloseCircleOutlined />,
  CLASS_SPOT_CONFIRMED: <CalendarOutlined />,
  CLASS_BOOKING_CANCELLED: <CloseCircleOutlined />,
  TRIAL_ENDED: <UserAddOutlined />,
  ENQUIRY_ONLINE: <UserAddOutlined />,
  REPORT_READY: <FileTextOutlined />,
};

/** Types with their own title in the app's language; the rest show the server's title. */
const TITLED: NotificationType[] = ['CLASS_BOOKING_CANCELLED', 'TRIAL_ENDED', 'ENQUIRY_ONLINE', 'REPORT_READY'];

/** The screen a notification opens, per role (Design.md 8.6). Null: the row only expands. */
export const destinationFor = (type: NotificationType | undefined, role: UserRole, refKey?: string | null): string | null => {
  const staff = role === 'GYM_OWNER' || role === 'BRANCH_ADMIN';
  const home = homeFor(role);
  switch (type) {
    case 'NEW_REGISTRATION':
      return staff ? `${home}/approvals` : null;
    case 'TRIAL_ENDED':
    case 'ENQUIRY_ONLINE':
      return staff ? `${home}/enquiries` : null;
    case 'MEMBERSHIP_EXPIRY':
      return staff ? `${home}/renewals` : role === 'MEMBER' ? '/app/me/membership' : null;
    case 'MEMBERSHIP_EXPIRED':
    case 'MEMBER_APPROVED':
      return role === 'MEMBER' ? '/app/me/membership' : null;
    case 'GYM_SUBSCRIPTION_EXPIRY':
    case 'GYM_STATUS_CHANGED':
      return role === 'GYM_OWNER' ? '/owner/subscription' : null;
    case 'ACCOUNT_DELETION_REQUESTED':
      return staff ? `${home}/delete-requests` : null;
    case 'ACCOUNT_DELETION_REJECTED':
      return role === 'MEMBER' ? '/app/me/data' : null;
    case 'REPORT_READY': {
      // refKey "REPORT:<id>" opens that report; without it, the list (D97)
      const id = /^REPORT:(\d+)$/.exec(refKey ?? '')?.[1];
      return role === 'MEMBER' ? (id ? `/app/me/reports/${id}` : '/app/me/reports') : null;
    }
    case 'CLASS_SPOT_CONFIRMED':
    case 'CLASS_BOOKING_CANCELLED':
      return role === 'MEMBER' ? '/app/classes' : null;
    default:
      return null;
  }
};

const listKey = ['notifications', 'list'] as const;

/** `/{area}/notifications` for every signed-in role (Design.md 8.6). */
export const NotificationsPage = () => {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const role = useAuthStore((s) => s.user?.role) ?? 'MEMBER';
  const { values, page, set } = useUrlState(['show'] as const);
  const unreadOnly = values.show === 'unread';

  const query = usePagedQuery<Notification>({
    queryKey: [...listKey, unreadOnly ? 'unread' : 'all'],
    fetchPage: (p) => http.get<Page<Notification>>('/notifications', { unreadOnly, page: p, size: 20 }),
    page,
    accumulate: true,
  });
  const unread = useQuery({
    queryKey: unreadCountKey,
    queryFn: async () => (await http.get<{ count: number }>('/notifications/unread-count')).count,
    staleTime: 30_000,
  });

  // Invalidating the "notifications" prefix refreshes the list and the bell badge together
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['notifications'] });
  const markAll = useMutation({
    mutationFn: () => http.patch<{ updated: number }>('/notifications/read-all'),
    onSuccess: () => {
      toast.success(t('account2.notifications.markedAll'));
      void refresh();
    },
    onError: (error) => toast.error(toApiError(error).message ?? t('errors.generic')),
  });

  const hasMore = page + 1 < query.totalPages;

  return (
    <div className="pp-page">
      <PageHeader
        title={t('account2.notifications.title')}
        actions={
          <Button loading={markAll.isPending} disabled={!unread.data} onClick={() => markAll.mutate()}>
            {t('account2.notifications.markAll')}
          </Button>
        }
      />
      <Segmented
        className="pp-notifications__filter"
        aria-label={t('account2.notifications.filterLabel')}
        value={unreadOnly ? 'unread' : 'all'}
        onChange={(v) => set({ show: v === 'unread' ? 'unread' : null })}
        options={[
          { value: 'all', label: t('account2.notifications.all') },
          { value: 'unread', label: t('account2.notifications.unread') },
        ]}
      />
      {query.isLoading ? (
        <PageSkeleton variant="list" />
      ) : query.error && !query.items.length ? (
        <QueryError error={query.error} onRetry={query.refetch} />
      ) : !query.items.length ? (
        <EmptyState title={t(unreadOnly ? 'account2.notifications.emptyUnread' : 'account2.notifications.empty')} />
      ) : (
        <div className="pp-card-list">
          <Stagger as="ul" className="pp-notifications">
            {query.items.map((n) => (
              <NotificationRow key={n.id} notification={n} role={role} onRead={refresh} />
            ))}
          </Stagger>
          {/* Partial: a later page failed, the loaded rows stay usable */}
          {query.error && <QueryError error={query.error} onRetry={query.refetch} />}
          <p className="pp-card-list__count" aria-live="polite">
            {t('list.showing', { shown: query.items.length, total: query.total })}
          </p>
          {hasMore && (
            <Button block size="large" loading={query.isFetchingMore} onClick={() => set({ page: page + 1 })}>
              {t('list.loadMore')}
            </Button>
          )}
        </div>
      )}
    </div>
  );
};

const NotificationRow = ({ notification: n, role, onRead }: { notification: Notification; role: UserRole; onRead: () => void }) => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [expanded, setExpanded] = useState(false);
  const type = n.type;
  const to = destinationFor(type, role, n.refKey);
  const markRead = useMutation({
    mutationFn: () => http.patch<Notification>(`/notifications/${n.id}/read`),
    onSuccess: onRead,
  });

  const open = () => {
    if (!n.read) markRead.mutate();
    if (to) navigate(to);
    else setExpanded((e) => !e);
  };

  return (
    <button
      type="button"
      className={`pp-notification pp-pressable${n.read ? '' : ' pp-notification--unread'}`}
      onClick={open}
      aria-expanded={to ? undefined : expanded}
    >
      <span className="pp-notification__icon" aria-hidden="true">
        {(type && ICONS[type]) ?? <BellOutlined />}
      </span>
      <span className="pp-notification__body">
        <span className="pp-notification__title">
          {!n.read && <span className="pp-visually-hidden">{t('account2.notifications.unreadLabel')}: </span>}
          {type && TITLED.includes(type) ? t(`account2.notifications.type.${type}`) : n.title}
        </span>
        <span className={`pp-notification__message${expanded ? ' pp-notification__message--open' : ''}`}>{n.message}</span>
        <time className="pp-notification__time" dateTime={n.createdAt} title={formatDateTime(n.createdAt)}>
          {formatRelative(n.createdAt)}
        </time>
      </span>
    </button>
  );
};
