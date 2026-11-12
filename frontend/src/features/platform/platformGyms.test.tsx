import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { platformRoutes } from './routes';

vi.setConfig({ testTimeout: 60_000 });

const calls: string[] = [];
const serve = (handler: (c: InternalAxiosRequestConfig) => unknown) => {
  calls.length = 0;
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    calls.push(config.url ?? '');
    if (config.responseType === 'blob') return { status: 200, statusText: '', headers: {}, config, data: new Blob(['png'], { type: 'image/png' }) };
    const data = handler(config);
    if (data === undefined) return Promise.reject(Object.assign(new Error('404'), { response: { status: 404, data: { success: false, errorCode: 'NOT_FOUND' } } }));
    return { status: 200, statusText: '', headers: {}, config, data: { success: true, data } };
  });
};
const renderAt = (path: string) => {
  signIn('PLATFORM_ADMIN');
  const router = createMemoryRouter([{ path: '/platform', children: platformRoutes }], { initialEntries: [path] });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
};

const listItem = { id: 7, gymCode: 'GYM0007', name: 'Iron Temple Fitness', ownerName: 'Rahul Sharma', city: 'Pune', status: 'ACTIVE', currentPlanName: 'Pro', branchCount: 2, activeMembers: 38, totalMembers: 45 };
const detail = {
  id: 7,
  gymCode: 'GYM0007',
  name: 'Iron Temple Fitness',
  ownerName: 'Rahul Sharma',
  status: 'ACTIVE',
  usage: {},
  branches: [
    {
      id: 11,
      branchCode: 'GYM0007-B1',
      name: 'Kothrud',
      city: 'Pune',
      address: 'Karve Road',
      phone: '9876543210',
      status: 'ACTIVE',
      attendanceEnabled: true,
      geofenceEnabled: true,
      activeMembers: 30,
      pendingMembers: 2,
      totalMembers: 36,
      joinUrl: 'https://syno.app/join/abc123',
      admins: [{ id: 3, fullName: 'Neha Joshi', staffCode: 'GYM0007-B1-A1', email: null, phone: '9811111111', status: 'ACTIVE' }],
    },
  ],
};

describe('platform gyms and branch join QR (D96)', () => {
  beforeEach(() => {
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:qr'), revokeObjectURL: vi.fn() }));
  });

  it('lists gyms with branch and member counts', async () => {
    serve((c) => (c.url === '/platform/gyms' ? { items: [listItem], page: 0, size: 20, totalItems: 1, totalPages: 1 } : undefined));
    renderAt('/platform/gyms');
    expect(await screen.findAllByText(/38 active \/ 45/)).not.toHaveLength(0);
    expect(screen.getAllByText(/2 branches|^2$/).length).toBeGreaterThan(0);
  });

  it('shows each branch with counts and branch admins, and its join QR with download, print and copy', async () => {
    serve((c) => (c.url === '/platform/gyms/7' ? detail : undefined));
    const writeText = vi.fn(async () => undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    renderAt('/platform/gyms/7?tab=branches');
    const card = (await screen.findByRole('heading', { name: 'Kothrud' })).closest('section')!;
    expect(within(card).getByText('Karve Road', { exact: false })).toBeInTheDocument();
    expect(within(card).getByText('Neha Joshi')).toBeInTheDocument();
    expect(within(card).getByText('GYM0007-B1-A1')).toBeInTheDocument();
    expect(within(card).getByText('Punch-in area set')).toBeInTheDocument();
    expect(within(card).getByText('36')).toBeInTheDocument();
    fireEvent.click(within(card).getByRole('button', { name: /Join QR/ }));
    const sheet = await screen.findByRole('dialog');
    expect(await within(sheet).findByRole('img', { name: 'Member join QR code of Kothrud' })).toHaveAttribute('src', 'blob:qr');
    expect(within(sheet).getByText(/wait for the gym owner or branch admin to approve/)).toBeInTheDocument();
    expect(calls).toContain('/platform/gyms/7/branches/11/join-qr');
    fireEvent.click(within(sheet).getByRole('button', { name: /Copy link/ }));
    await waitFor(() => expect(writeText).toHaveBeenCalledWith('https://syno.app/join/abc123'));
    expect(within(sheet).getByRole('button', { name: /Download PNG/ })).toBeInTheDocument();
    expect(within(sheet).getByRole('button', { name: /Print poster/ })).toBeInTheDocument();
  });
});
