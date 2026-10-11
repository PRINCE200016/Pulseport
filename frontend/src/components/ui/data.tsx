import type { ReactNode } from 'react';
import { Button, Grid, Table, type TableColumnsType } from 'antd';
import { useQueries, type QueryKey } from '@tanstack/react-query';
import { useTranslation } from 'react-i18next';
import { toApiError } from '../../api/errors';
import type { Page } from '../../api/http';
import { ErrorResult } from '../ErrorResult';
import { Stagger } from '../motion/motion';
import { EmptyState, PageSkeleton } from './Page';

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
  return (
    <div className="pp-query-error" role="alert">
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

interface DataTableProps<T> {
  columns: TableColumnsType<T>;
  rowKey: keyof T & string;
  query: ReturnType<typeof usePagedQuery<T>>;
  page: number;
  onPageChange: (page: number) => void;
  /** Phone card for one row (ListCard). */
  mobileRender: (row: T) => ReactNode;
  empty: { title: string; description?: string; action?: ReactNode };
  /** Desktop row click (opens the detail page). */
  onRowClick?: (row: T) => void;
  caption?: string;
}

/**
 * AntD Table with server pagination from lg; below lg a stack of ListCards with Load more
 * (Design.md 7.1 DataTable, 6.5). Numeric columns should set align: 'right'.
 */
export const DataTable = <T extends object>({
  columns,
  rowKey,
  query,
  page,
  onPageChange,
  mobileRender,
  empty,
  onRowClick,
  caption,
}: DataTableProps<T>) => {
  const { t } = useTranslation();
  const compact = useIsCompact();

  if (query.isLoading) return <PageSkeleton variant="list" />;
  if (query.error && !query.items.length) return <QueryError error={query.error} onRetry={query.refetch} />;
  if (!query.items.length) return <EmptyState {...empty} />;

  if (compact) {
    const hasMore = page + 1 < query.totalPages;
    return (
      <div className="pp-card-list">
        <Stagger className="pp-card-list__items">
          {query.items.map((row) => (
            <div key={String(row[rowKey])}>{mobileRender(row)}</div>
          ))}
        </Stagger>
        <p className="pp-card-list__count" aria-live="polite">
          {t('list.showing', { shown: query.items.length, total: query.total })}
        </p>
        {hasMore && (
          <Button block size="large" loading={query.isFetchingMore} onClick={() => onPageChange(page + 1)}>
            {t('list.loadMore')}
          </Button>
        )}
      </div>
    );
  }

  return (
    <Table<T>
      className="pp-data-table"
      columns={columns}
      dataSource={query.items}
      rowKey={rowKey}
      caption={caption ? <span className="pp-visually-hidden">{caption}</span> : undefined}
      onRow={onRowClick ? (row) => ({ onClick: () => onRowClick(row), className: 'pp-row-link' }) : undefined}
      pagination={{
        current: page + 1,
        pageSize: query.size,
        total: query.total,
        showSizeChanger: false,
        onChange: (next) => onPageChange(next - 1),
        showTotal: (total) => t('list.total', { count: total }),
      }}
      scroll={{ x: 'max-content' }}
    />
  );
};
