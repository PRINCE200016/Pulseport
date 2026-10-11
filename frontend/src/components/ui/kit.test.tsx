import { describe, expect, it, vi } from 'vitest';
import { act, render, renderHook, screen } from '@testing-library/react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { AxiosError } from 'axios';
import type { ReactNode } from 'react';
import '../../i18n/i18n';
import { formatCurrency, formatDate, formatMinutes, formatNumber, toDate } from '../../utils/format';
import { applyServerErrors } from '../form/form';
import { useUrlState } from '../../hooks/useUrlState';
import { DataTable, usePagedQuery } from './data';
import { ListCard } from './Page';

describe('format', () => {
  it('uses Indian digit grouping and rupees', () => {
    expect(formatNumber(100000)).toBe('1,00,000');
    expect(formatCurrency(1500)).toBe('₹1,500');
    expect(formatCurrency('2499.50')).toBe('₹2,499.50');
  });

  it('reads API dates as local calendar days', () => {
    expect(toDate('2026-10-09').getDate()).toBe(9);
    expect(formatDate('2026-10-09')).toBe('09 Oct 2026');
  });

  it('formats durations', () => {
    expect(formatMinutes(440)).toBe('7 h 20 m');
    expect(formatMinutes(45)).toBe('45 m');
  });
});

describe('applyServerErrors', () => {
  const failure = (data: object) =>
    new AxiosError('x', '400', undefined, null, { status: 400, statusText: '', headers: {}, config: {} as never, data });

  it('puts field errors on nested fields', () => {
    const { result } = renderHook(() => useForm<{ owner: { email: string } }>());
    act(() => {
      applyServerErrors(
        failure({ errorCode: 'DUPLICATE', fieldErrors: [{ field: 'owner.email', message: 'Email already registered' }] }),
        result.current.setError,
      );
    });
    expect(result.current.getFieldState('owner.email').error?.message).toBe('Email already registered');
  });
});

describe('useUrlState', () => {
  it('keeps filters in the URL and resets the page when a filter changes', () => {
    let search = '';
    const Probe = () => {
      search = useLocation().search;
      return null;
    };
    const wrapper = ({ children }: { children: ReactNode }) => (
      <MemoryRouter initialEntries={['/owner/members?page=3&status=ACTIVE']}>
        {children}
        <Probe />
      </MemoryRouter>
    );
    const { result } = renderHook(() => useUrlState(['status', 'search'] as const), { wrapper });
    expect(result.current.values.status).toBe('ACTIVE');
    expect(result.current.page).toBe(3);

    act(() => result.current.set({ search: 'rahul' }));
    expect(search).toBe('?status=ACTIVE&search=rahul');

    act(() => result.current.set({ page: 1 }));
    expect(search).toContain('page=1');
  });
});

describe('DataTable on phone', () => {
  const rows = [
    { id: 1, name: 'Rahul Sharma' },
    { id: 2, name: 'Priya Nair' },
  ];

  const Harness = ({ fetchPage }: { fetchPage: (page: number) => Promise<{ items: typeof rows; page: number; size: number; totalItems: number; totalPages: number }> }) => {
    const query = usePagedQuery({ queryKey: ['members'], fetchPage, page: 0, accumulate: true });
    return (
      <DataTable
        columns={[{ title: 'Name', dataIndex: 'name' }]}
        rowKey="id"
        query={query}
        page={0}
        onPageChange={() => {}}
        mobileRender={(row) => <ListCard title={row.name} />}
        empty={{ title: 'No members yet' }}
      />
    );
  };

  const renderTable = (fetchPage: Parameters<typeof Harness>[0]['fetchPage']) =>
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <MemoryRouter>
          <Harness fetchPage={fetchPage} />
        </MemoryRouter>
      </QueryClientProvider>,
    );

  it('renders cards with a Load more button when more pages exist', async () => {
    renderTable(vi.fn(async () => ({ items: rows, page: 0, size: 2, totalItems: 5, totalPages: 3 })));
    expect(await screen.findByText('Rahul Sharma')).toBeInTheDocument();
    expect(screen.getByText('Showing 2 of 5')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Load more' })).toBeInTheDocument();
  });

  it('shows the empty state', async () => {
    renderTable(vi.fn(async () => ({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 })));
    expect(await screen.findByText('No members yet')).toBeInTheDocument();
  });
});
