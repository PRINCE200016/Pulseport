import { beforeAll, describe, expect, it, vi } from 'vitest';
import { configure, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import '../../i18n/strings/admin';
import { apiClient } from '../../api/axios';
import { signIn } from '../../test/render';
import { ownerRoutes } from './routes';
import { toRequest } from './GymPagePage';

configure({ asyncUtilTimeout: 10000 });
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

const empty = { facilities: [], openingHours: [], showPrices: true, photos: [], maxPhotos: 6 };
const gym = { id: 7, gymCode: 'GYM0007', name: 'Iron Temple', status: 'ACTIVE' };
const photo = (id: number) => ({ id, url: `https://res.cloudinary.com/x/${id}.jpg`, caption: `Photo ${id}`, position: id });

const renderEditor = () => {
  signIn('GYM_OWNER', { gymId: 7 });
  const router = createMemoryRouter([{ path: '/owner', children: ownerRoutes }], { initialEntries: ['/owner/gym-page'] });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
};

const serverFor = (page: object, extra?: Handler) =>
  useServer((c) => {
    if (c.url === '/owner/gym-page' && c.method === 'get') return { data: page };
    if (c.url === '/owner/gym') return { data: gym };
    if (c.url === '/owner/membership-plans') return { data: { items: [], page: 0, size: 100, totalItems: 0, totalPages: 0 } };
    return extra?.(c);
  });

beforeAll(async () => {
  await import('./GymPagePage');
}, 60000);

describe('toRequest', () => {
  it('trims text, sends hours only when shown and drops times of closed days', () => {
    const body = toRequest({
      tagline: '  Strong  ',
      about: '',
      welcomeMessage: 'Hi',
      facilities: ['CARDIO'],
      hoursSet: true,
      openingHours: [
        { day: 'MON', closed: false, opens: '06:00', closes: '22:00' },
        { day: 'SUN', closed: true, opens: '06:00', closes: '22:00' },
      ],
      whatsapp: '',
      instagram: '@iron',
      website: '',
      offerTitle: '',
      offerDetails: '',
      offerEndsOn: '',
      showPrices: false,
    });
    expect(body.tagline).toBe('Strong');
    expect(body.openingHours).toEqual([
      { day: 'MON', closed: false, opens: '06:00', closes: '22:00' },
      { day: 'SUN', closed: true },
    ]);
    expect(body.offerEndsOn).toBeNull();
    expect(toRequest({ ...body, hoursSet: false, openingHours: [], offerEndsOn: null } as never).openingHours).toEqual([]);
  });
});

describe('gym page editor', () => {
  it('saves the page with facilities and seven days of hours', async () => {
    const user = userEvent.setup();
    const adapter = serverFor(empty, (c) => (c.url === '/owner/gym-page' && c.method === 'put' ? { data: { ...empty, tagline: 'Strong' } } : undefined));
    renderEditor();

    fireEvent.change(await screen.findByLabelText(/^Tagline/), { target: { value: 'Strong' } });
    await user.click(screen.getByRole('checkbox', { name: /Steam & sauna/ }));
    await user.click(screen.getByRole('switch', { name: 'Show opening hours' }));
    await user.click(screen.getByRole('button', { name: 'Save gym page' }));

    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.method === 'put' && c.url === '/owner/gym-page')).toBe(true));
    const body = JSON.parse(adapter.mock.calls.find(([c]) => c.method === 'put')![0].data as string);
    expect(body.tagline).toBe('Strong');
    expect(body.facilities).toEqual(['STEAM_SAUNA']);
    expect(body.openingHours).toHaveLength(7);
    expect(body.openingHours[6]).toEqual({ day: 'SUN', closed: true });
  });

  it('refuses a closing time before the opening time', async () => {
    const user = userEvent.setup();
    const adapter = serverFor(empty);
    renderEditor();

    await user.click(await screen.findByRole('switch', { name: 'Show opening hours' }));
    fireEvent.change(screen.getByLabelText('Monday closes at'), { target: { value: '05:00' } });
    await user.click(screen.getByRole('button', { name: 'Save gym page' }));

    expect(await screen.findByText('The closing time must be after the opening time.')).toBeInTheDocument();
    expect(adapter.mock.calls.some(([c]) => c.method === 'put')).toBe(false);
  });

  it('adds a photo, moves it and hides Add photo at six', async () => {
    const adapter = serverFor({ ...empty, photos: [photo(1)] }, (c) => {
      if (c.url === '/owner/gym-page/photos') return { status: 201, data: { ...empty, photos: [1, 2, 3, 4, 5, 6].map(photo) } };
      if (c.url === '/owner/gym-page/photos/order') return { data: { ...empty, photos: [2, 1, 3, 4, 5, 6].map(photo) } };
      return undefined;
    });
    renderEditor();

    await screen.findByRole('button', { name: /Add photo/ });
    fireEvent.change(document.querySelector('.pp-photo-tile--add input[type="file"]')!, {
      target: { files: [new File([new Uint8Array(10)], 'p', { type: 'image/jpeg' })] },
    });
    await waitFor(() => expect(screen.queryByRole('button', { name: /Add photo/ })).not.toBeInTheDocument());
    expect(adapter.mock.calls.find(([c]) => c.url === '/owner/gym-page/photos')![0].data).toBeInstanceOf(FormData);

    fireEvent.click(screen.getByRole('button', { name: 'Move photo 2 earlier' }));
    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.url === '/owner/gym-page/photos/order')).toBe(true));
    const order = adapter.mock.calls.find(([c]) => c.url === '/owner/gym-page/photos/order')![0];
    expect(JSON.parse(order.data as string)).toEqual({ photoIds: [2, 1, 3, 4, 5, 6] });
  });

  it('previews the page with unsaved changes', async () => {
    const user = userEvent.setup();
    serverFor({ ...empty, photos: [photo(1)] });
    renderEditor();

    fireEvent.change(await screen.findByLabelText(/^Tagline/), { target: { value: 'Unsaved tagline' } });
    await user.click(screen.getByRole('button', { name: /Preview/ }));
    const sheet = await screen.findByRole('dialog');
    expect(within(sheet).getByRole('article', { name: 'Welcome to Iron Temple' })).toBeInTheDocument();
    expect(within(sheet).getByText('Unsaved tagline')).toBeInTheDocument();
  });
});
