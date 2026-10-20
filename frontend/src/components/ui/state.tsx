import { Button, Grid } from 'antd';
import { ExclamationCircleOutlined } from '@ant-design/icons';
import { useTranslation } from 'react-i18next';
import { useQueries, type QueryKey } from '@tanstack/react-query';
import { toApiError } from '../../api/errors';
import type { Page } from '../../api/http';
import { ErrorResult } from '../ErrorResult';
import { UpgradeCard } from '../plans/features';

// Small state helpers kept apart from DataTable so light screens (the member app) do not load
// AntD's Table with them.

/** True below lg: tables become card lists, filters move into a sheet (Design.md 6.5). */
export const useIsCompact = () => !Grid.useBreakpoint().lg;
/** True below md: sheets open full screen, confirmations open as bottom sheets. */
export const useIsPhone = () => !Grid.useBreakpoint().md;

/** Error with what happened, a retry and the request id (Design.md 1.5 States). */
export const QueryError = ({ error, onRetry }: { error: unknown; onRetry?: () => void }) => {
  const { t } = useTranslation();
  const apiError = toApiError(error);
  if (apiError.code === 'NOT_FOUND') return <ErrorResult code={404} />;
  if (apiError.code === 'FORBIDDEN') return <ErrorResult code={403} />;
  if (apiError.code === 'FEATURE_NOT_IN_PLAN') return <UpgradeCard />;
  return (
    <div className="pp-query-error" role="alert">
      <span className="pp-query-error__art" aria-hidden="true">
        <ExclamationCircleOutlined />
      </span>
      <p className="pp-query-error__title">
        {apiError.code === 'OFFLINE' || apiError.code === 'NETWORK_ERROR' ? t('errors.network') : apiError.message ?? t('errors.generic')}
      </p>
      {apiError.requestId && <p className="pp-error-result__ref">{t('errors.ref', { requestId: apiError.requestId })}</p>}
      {onRetry && <Button onClick={onRetry}>{t('common.tryAgain')}</Button>}
    </div>
  );
};

interface PagedQuery<T> {
  queryKey: QueryKey;
  fetchPage: (page: number) => Promise<Page<T>>;
  /** Page from the URL (0-based). */
  page: number;
  /** Phone keeps every page up to `page` (Load more); desktop shows only `page`. */
  accumulate: boolean;
}

/** Server pagination for DataTable: a single page on desktop, pages 0..page stacked on phone. */
export const usePagedQuery = <T,>({ queryKey, fetchPage, page, accumulate }: PagedQuery<T>) => {
  const pages = accumulate ? Array.from({ length: page + 1 }, (_, i) => i) : [page];
  const results = useQueries({
    queries: pages.map((p) => ({ queryKey: [...queryKey, p], queryFn: () => fetchPage(p) })),
  });
  const last = results[results.length - 1];
  const items = results.flatMap((r) => r.data?.items ?? []);
  return {
    items,
    total: last?.data?.totalItems ?? results[0]?.data?.totalItems ?? 0,
    totalPages: last?.data?.totalPages ?? 0,
    size: last?.data?.size ?? 20,
    isLoading: results[0]?.isLoading ?? true,
    isFetchingMore: results.length > 1 && !!last?.isLoading,
    error: results.find((r) => r.error)?.error,
    refetch: () => results.forEach((r) => void r.refetch()),
  };
};
