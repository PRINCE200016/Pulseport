import { beforeAll, describe, expect, it, vi } from 'vitest';
import { configure, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import '../../i18n/strings/admin';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { ownerRoutes } from './routes';
import { LOGO_MAX_BYTES, logoIssue } from './GymLogoSection';

configure({ asyncUtilTimeout: 10000 });
// Typing into dialogs is slow on a busy machine; the default 5 s is too tight for these flows
vi.setConfig({ testTimeout: 45_000 });

type Reply = { status?: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;

const useServer = (handler: Handler) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply = handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: `No mock for ${config.url}` } };
    const status = reply.status ?? 200;
    const body = status >= 400 ? reply.data : { success: true, data: reply.data };
    const response = { status, data: body, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const LOGO = 'https://res.cloudinary.com/demo/image/upload/v1/pulseport/gyms/7/logo.png';
const gym = (logoUrl?: string) => ({
  id: 7,
  gymCode: 'GYM0007',
  name: 'Iron Temple Fitness',
  ownerName: 'Rahul Sharma',
  email: 'hello@irontemple.in',
  phone: '9876543210',
  city: 'Pune',
  state: 'Maharashtra',
  timezone: 'Asia/Kolkata',
  status: 'ACTIVE',
  logoUrl,
});

const renderGymProfile = () => {
  signIn('GYM_OWNER', { gymId: 7 });
  const router = createMemoryRouter([{ path: '/owner', children: ownerRoutes }], { initialEntries: ['/owner/gym'] });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
};

const file = (type: string, size = 2048) => new File([new Uint8Array(size)], 'logo', { type });
const chooseFile = (f: File) => fireEvent.change(document.querySelector('input[type="file"]')!, { target: { files: [f] } });

beforeAll(async () => {
  await import('./GymProfilePage');
}, 60000);

describe('logoIssue', () => {
  it('accepts PNG, JPEG and WebP up to 1 MB, like the server', () => {
    expect(logoIssue(file('image/png'))).toBeNull();
    expect(logoIssue(file('image/jpeg'))).toBeNull();
    expect(logoIssue(file('image/webp'))).toBeNull();
    expect(logoIssue(file('image/svg+xml'))).toBe('owner.logo.wrongType');
    expect(logoIssue(file('image/png', LOGO_MAX_BYTES + 1))).toBe('owner.logo.tooBig');
  });
});

describe('gym logo', () => {
  it('uploads a chosen image as multipart and shows it', async () => {
    const adapter = useServer((c) => {
      if (c.url === '/owner/gym') return { data: gym() };
      if (c.url === '/owner/gym/logo' && c.method === 'put') return { data: gym(LOGO) };
      return undefined;
    });
    renderGymProfile();

    await screen.findByRole('button', { name: /Upload logo/ });
    chooseFile(file('image/png'));

    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/owner/gym/logo' && c.method === 'put')).toBe(true));
    const call = adapter.mock.calls.find(([c]) => c.url === '/owner/gym/logo')![0];
    expect(call.data).toBeInstanceOf(FormData);
    expect((call.data as FormData).get('file')).toBeInstanceOf(File);
    expect(await screen.findByRole('img', { name: 'Logo of Iron Temple Fitness' })).toHaveAttribute('src', LOGO);
    expect(screen.getByRole('button', { name: /Replace/ })).toBeInTheDocument();
  });

  it('refuses a wrong type or a large file before uploading', async () => {
    const adapter = useServer((c) => (c.url === '/owner/gym' ? { data: gym() } : undefined));
    renderGymProfile();

    await screen.findByRole('button', { name: /Upload logo/ });
    chooseFile(file('image/svg+xml'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Choose a PNG, JPEG or WebP image.');
    chooseFile(file('image/png', LOGO_MAX_BYTES + 1));
    expect(await screen.findByText('The image must be 1 MB or smaller.')).toBeInTheDocument();
    expect(adapter.mock.calls.some(([c]) => c.url === '/owner/gym/logo')).toBe(false);
  });

  it('explains when image storage is unavailable', async () => {
    useServer((c) => {
      if (c.url === '/owner/gym') return { data: gym() };
      if (c.url === '/owner/gym/logo')
        return { status: 503, data: { success: false, errorCode: 'STORAGE_UNAVAILABLE', message: 'Image storage is unavailable' } };
      return undefined;
    });
    renderGymProfile();

    await screen.findByRole('button', { name: /Upload logo/ });
    chooseFile(file('image/png'));
    expect(await screen.findByText('Logo uploads are not available right now. Please try again later.')).toBeInTheDocument();
  });

  it('removes the logo after a confirmation', async () => {
    const adapter = useServer((c) => {
      if (c.url === '/owner/gym') return { data: gym(LOGO) };
      if (c.url === '/owner/gym/logo' && c.method === 'delete') return { data: gym() };
      return undefined;
    });
    renderGymProfile();

    fireEvent.click(await screen.findByRole('button', { name: /Remove/ }));
    const confirm = await screen.findAllByRole('button', { name: 'Remove' });
    fireEvent.click(confirm[confirm.length - 1]!);

    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/owner/gym/logo' && c.method === 'delete')).toBe(true));
    expect(await screen.findByRole('button', { name: /Upload logo/ })).toBeInTheDocument();
  });
});

describe('monthly report by email (#19, D84)', () => {
  it('shows the setting with the last report and turns it off', async () => {
    const puts: unknown[] = [];
    useServer((c) => {
      if (c.url === '/owner/gym') return { data: gym() };
      if (c.url === '/owner/monthly-report' && c.method === 'put') {
        puts.push(JSON.parse(String(c.data)));
        return { data: { enabled: false, lastSentFor: '2026-09' } };
      }
      if (c.url === '/owner/monthly-report') return { data: { enabled: true, lastSentFor: '2026-09' } };
    });
    renderGymProfile();
    const toggle = await screen.findByRole('switch', { name: /Monthly report by email/ });
    await waitFor(() => expect(toggle).toBeChecked());
    expect(await screen.findByText(/Last sent: Sept? 2026 report/)).toBeInTheDocument();
    fireEvent.click(toggle);
    await waitFor(() => expect(puts).toEqual([{ enabled: false }]));
    await waitFor(() => expect(toggle).not.toBeChecked());
  });
});
