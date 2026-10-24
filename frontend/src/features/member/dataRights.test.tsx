import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ReactElement } from 'react';
import { configure, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import '../../i18n/strings/member';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { GymBrandSlot } from '../../components/brand/GymBrandSlot';
import { DataPage } from './pages/DataPage';
import { MeHubPage } from './pages/MeHubPage';
import { FeatureTiles } from './components/FeatureTiles';

configure({ asyncUtilTimeout: 10000 });
// Typing into dialogs is slow on a busy machine; the default 5 s is too tight for these flows
vi.setConfig({ testTimeout: 45_000 });

type Reply = { status?: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;

const useServer = (handler: Handler) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply = handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: `No mock for ${config.url}` } };
    const status = reply.status ?? 200;
    const body = status >= 400 ? reply.data : config.responseType === 'blob' ? reply.data : { success: true, data: reply.data };
    const response = { status, data: body, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const renderAt = (element: ReactElement, path = '/app/me/data') => {
  const router = createMemoryRouter([{ path, element }], { initialEntries: [path] });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
};

beforeEach(() => {
  signIn('MEMBER', { gymId: 7, branchId: 11 });
  URL.createObjectURL = vi.fn(() => 'blob:data');
  URL.revokeObjectURL = vi.fn();
});

describe('Your data: download', () => {
  it('downloads Excel by default and JSON when chosen', async () => {
    const adapter = useServer((c) => {
      if (c.url === '/me/delete-request') return { data: null };
      if (c.url?.startsWith('/me/data-export')) return { data: new Blob(['x']) };
      return undefined;
    });
    renderAt(<DataPage />);

    fireEvent.click(await screen.findByRole('button', { name: /Download my data/ }));
    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/me/data-export?format=xlsx')).toBe(true));

    fireEvent.click(screen.getByText('JSON'));
    fireEvent.click(screen.getByRole('button', { name: /Download my data/ }));
    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/me/data-export?format=json')).toBe(true));
  });
});

describe('Your data: account deletion', () => {
  it('sends a request with the reason after a confirmation, then shows it as pending', async () => {
    const user = userEvent.setup();
    const adapter = useServer((c) => {
      if (c.url === '/me/delete-request' && c.method === 'get') return { data: null };
      if (c.url === '/me/delete-request' && c.method === 'post')
        return { status: 201, data: { id: 9, status: 'PENDING', reason: 'Moving away', requestedAt: '2026-10-14T06:00:00Z' } };
      return undefined;
    });
    renderAt(<DataPage />);

    await user.type(await screen.findByLabelText(/Reason for your gym/), 'Moving away');
    await user.click(screen.getByRole('button', { name: 'Request account deletion' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText(/cannot be brought back/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Send request' }));

    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.method === 'post')).toBe(true));
    const call = adapter.mock.calls.find(([c]) => c.method === 'post')![0];
    expect(JSON.parse(call.data as string)).toEqual({ reason: 'Moving away' });
    expect(await screen.findByText(/Your gym will review it/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Request account deletion' })).not.toBeInTheDocument();
  });

  it('treats an envelope without data as "never asked" (the API omits null fields)', async () => {
    // Regression: GET /me/delete-request answers { success: true } with no data key
    apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => ({
      status: 200,
      data: { success: true },
      headers: {},
      config,
      statusText: '',
    }));
    renderAt(<DataPage />);

    expect(await screen.findByRole('button', { name: 'Request account deletion' })).toBeInTheDocument();
    expect(screen.queryByText(/Can't reach SYNO/)).not.toBeInTheDocument();
  });

  it('a pending request hides the form', async () => {
    useServer((c) => (c.url === '/me/delete-request' ? { data: { id: 9, status: 'PENDING', requestedAt: '2026-10-14T06:00:00Z' } } : undefined));
    renderAt(<DataPage />);

    expect(await screen.findByText(/Deletion requested on/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Request account deletion' })).not.toBeInTheDocument();
  });

  it('a rejected request shows the gym reason and allows asking again', async () => {
    useServer((c) =>
      c.url === '/me/delete-request'
        ? { data: { id: 9, status: 'REJECTED', processedAt: '2026-10-13T06:00:00Z', rejectionReason: 'Fees are due' } }
        : undefined,
    );
    renderAt(<DataPage />);

    expect(await screen.findByText(/Reason: Fees are due/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Request account deletion' })).toBeInTheDocument();
  });
});

describe('GymBrandSlot', () => {
  it('shows the gym logo and name from /auth/me', async () => {
    useServer((c) =>
      c.url === '/auth/me' ? { data: { id: 1, role: 'MEMBER', fullName: 'Rahul', gymName: 'Iron Temple', gymLogoUrl: 'https://res.cloudinary.com/x/logo.png' } } : undefined,
    );
    renderAt(<GymBrandSlot />, '/app');

    expect(await screen.findByText('Iron Temple')).toBeInTheDocument();
    expect(document.querySelector('img.pp-gym-brand__logo')?.getAttribute('src')).toBe('https://res.cloudinary.com/x/logo.png');
  });

  it('falls back to the SYNO mark when the logo cannot load, and to the full lockup without a gym', async () => {
    useServer((c) =>
      c.url === '/auth/me' ? { data: { id: 1, role: 'MEMBER', fullName: 'Rahul', gymName: 'Iron Temple', gymLogoUrl: 'https://res.cloudinary.com/x/broken.png' } } : undefined,
    );
    renderAt(<GymBrandSlot />, '/app');

    await screen.findByText('Iron Temple');
    fireEvent.error(document.querySelector('img.pp-gym-brand__logo')!);
    await waitFor(() => expect(document.querySelector('img.pp-gym-brand__logo')).toBeNull());
    expect(screen.getByText('Iron Temple')).toBeInTheDocument();
  });

  it('keeps the SYNO lockup when /auth/me has no gym', async () => {
    useServer((c) => (c.url === '/auth/me' ? { data: { id: 1, role: 'MEMBER', fullName: 'Rahul' } } : undefined));
    renderAt(<GymBrandSlot />, '/app');

    await waitFor(() => expect(document.querySelector('.pp-gym-brand')).toBeNull());
  });
});

describe('Profile hub', () => {
  it('links to Your data and says when a deletion was requested', async () => {
    useServer((c) => {
      if (c.url === '/me/profile') return { data: { fullName: 'Rahul Sharma', memberCode: 'GYM0007-M0042', gymName: 'Iron Temple', goals: null } };
      if (c.url === '/me/home') return { data: { streak: 0 } };
      if (c.url === '/me/attendance') return { data: { attendanceEnabled: false, visits: { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 } } };
      if (c.url === '/me/delete-request') return { data: { id: 9, status: 'PENDING', requestedAt: '2026-10-14T06:00:00Z' } };
      return undefined;
    });
    renderAt(<MeHubPage />, '/app/me');

    expect(await screen.findByRole('link', { name: /Your data.*Deletion requested/ })).toHaveAttribute('href', '/app/me/data');
    // No branch location in this profile: no Directions row
    expect(screen.queryByRole('link', { name: /Directions to/ })).not.toBeInTheDocument();
  });

  it('gives directions to the member’s branch from a Home tile when it has a location (D52, D63)', async () => {
    useServer((c) => {
      if (c.url === '/me/profile')
        return {
          data: {
            fullName: 'Rahul Sharma',
            gymName: 'Iron Temple',
            branchName: 'Kothrud',
            goals: null,
            branchLocation: { address: '12 MG Road, Pune', latitude: 18.52043, longitude: 73.856744 },
          },
        };
      if (c.url === '/me/home') return { data: { streak: 0 } };
      return undefined;
    });
    renderAt(<FeatureTiles />, '/app');

    const link = await screen.findByRole('link', { name: /Directions.*Find Kothrud on the map/ });
    expect(link).toHaveAttribute('href', 'https://www.google.com/maps/dir/?api=1&destination=18.52043,73.856744');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
  });
});
