import { useEffect } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { BellOutlined } from '@ant-design/icons';
import { apiClient } from '../api/axios';
import type { ApiEnvelope } from '../api/errors';

export const unreadCountKey = ['notifications', 'unread-count'] as const;

/**
 * Bell with the unread count (Design.md 7.1): polled every 60 s while the page is visible and
 * refetched after each navigation. Opens the notifications page of the current area.
 */
export const NotificationBell = ({ to }: { to: string }) => {
  const { t } = useTranslation();
  const { pathname } = useLocation();
  const { data: count = 0, refetch } = useQuery({
    queryKey: unreadCountKey,
    queryFn: async () =>
      (await apiClient.get<ApiEnvelope<{ count: number }>>('/notifications/unread-count')).data.data.count,
    refetchInterval: 60_000,
    refetchIntervalInBackground: false,
    staleTime: 30_000,
  });

  useEffect(() => {
    void refetch();
  }, [pathname, refetch]);

  const label = count > 0 ? t('notifications.bellUnread', { count }) : t('notifications.bell');
  return (
    <Link to={to} className="pp-icon-btn pp-pressable" aria-label={label}>
      <span className="pp-bell" aria-hidden="true">
        <BellOutlined />
        {count > 0 && <span className="pp-badge pp-badge--bell">{count > 99 ? '99+' : count}</span>}
      </span>
    </Link>
  );
};
