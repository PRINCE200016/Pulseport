import type { ReactNode } from 'react';
import { Button, Table, type TableColumnsType } from 'antd';
import { useTranslation } from 'react-i18next';
import { Stagger } from '../motion/motion';
import { EmptyState, PageSkeleton } from './Page';

export { QueryError, useIsCompact, useIsPhone, usePagedQuery } from './state';
import { QueryError, useIsCompact, usePagedQuery } from './state';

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
