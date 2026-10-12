import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { configure, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { ownerRoutes } from './routes';
import { rangeIssue, reportUrl } from './ReportsPage';

configure({ asyncUtilTimeout: 10000 });

const branches = { items: [{ id: 11, name: 'Koramangala', status: 'ACTIVE' }], page: 0, size: 100, totalItems: 1, totalPages: 1 };

/** Branch list as JSON, report downloads as a blob with the server's file name; other calls 404. */
const useServer = (reportStatus = 200) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    if (config.url === '/owner/branches') return { status: 200, data: { success: true, data: branches }, headers: {}, config, statusText: '' };
    if (config.url?.startsWith('/owner/reports/')) {
      if (reportStatus >= 400) {
        const data = new Blob([JSON.stringify({ success: false, errorCode: 'VALIDATION_ERROR', message: 'This report has 62,000 rows' })]);
        throw new AxiosError('failed', String(reportStatus), config, null, { status: reportStatus, data, headers: {}, config, statusText: '' });
      }
      return {
        status: 200,
        data: new Blob(['x']),
        headers: { 'content-disposition': 'attachment; filename="pulseport-gym0007-renewals-2026-10-12-to-2026-11-11.pdf"' },
        config,
        statusText: '',
      };
    }
    throw new AxiosError('failed', '404', config, null, { status: 404, data: {}, headers: {}, config, statusText: '' });
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const renderReports = () => {
  const router = createMemoryRouter([{ path: '/owner', children: ownerRoutes }], { initialEntries: ['/owner/reports'] });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <App>
        <RouterProvider router={router} />
      </App>
    </QueryClientProvider>,
  );
};

const reportCalls = (adapter: ReturnType<typeof useServer>) =>
  adapter.mock.calls.map(([config]) => config.url as string).filter((url) => url.startsWith('/owner/reports/'));

beforeAll(async () => {
  await import('./ReportsPage');
}, 60000);
beforeEach(() => {
  signIn('GYM_OWNER');
  URL.createObjectURL = vi.fn(() => 'blob:report');
  URL.revokeObjectURL = vi.fn();
});
afterEach(() => vi.restoreAllMocks());

describe('reportUrl and rangeIssue', () => {
  it('sends only the filters that are set and no dates for the members report', () => {
    expect(reportUrl({ type: 'members', format: 'xlsx', from: '2026-10-01', to: '2026-10-12', branchId: '' })).toBe(
      '/owner/reports/members?format=xlsx',
    );
    expect(reportUrl({ type: 'activity', format: 'pdf', from: '2026-10-01', to: null, branchId: '11' })).toBe(
      '/owner/reports/activity?format=pdf&from=2026-10-01&branchId=11',
    );
  });

  it('refuses an end before the start and more than 366 days, like the server', () => {
    expect(rangeIssue('2026-10-12', '2026-10-11')).toBe('endBeforeStart');
    expect(rangeIssue('2026-01-01', '2027-01-01')).toBe(null); // 366 days, both ends included
    expect(rangeIssue('2026-01-01', '2027-01-02')).toBe('tooLong');
    expect(rangeIssue(null, '2026-10-11')).toBe(null);
  });
});

describe('reports screen', () => {
  it('downloads the chosen report and format with the server file name', async () => {
    const adapter = useServer();
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      expect(this.download).toBe('pulseport-gym0007-renewals-2026-10-12-to-2026-11-11.pdf');
    });
    renderReports();

    fireEvent.click(await screen.findByRole('radio', { name: /Renewals due/ }));
    fireEvent.click(screen.getByText('PDF'));
    const button = screen.getByRole('button', { name: /Download report/ });
    await waitFor(() => expect(button).toBeEnabled());
    fireEvent.click(button);

    await waitFor(() => expect(click).toHaveBeenCalled());
    expect(reportCalls(adapter)).toEqual(['/owner/reports/renewals?format=pdf']);
  });

  it('shows the server message when a report is refused', async () => {
    useServer(400);
    renderReports();
    const button = await screen.findByRole('button', { name: /Download report/ });
    await waitFor(() => expect(button).toBeEnabled());
    fireEvent.click(button);
    expect(await screen.findByText('This report has 62,000 rows')).toBeInTheDocument();
  });

  it('says that the members report has no dates', async () => {
    useServer();
    renderReports();
    expect(await screen.findByText(/today's list, so dates don't apply/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('radio', { name: /Member activity/ }));
    expect(await screen.findByText(/last 30 days/)).toBeInTheDocument();
  });
});
