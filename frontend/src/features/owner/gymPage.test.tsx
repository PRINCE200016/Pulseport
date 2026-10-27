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
import { branchAddress } from './BranchLocationSection';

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
    const own = extra?.(c);
    if (own) return own;
    if (c.url === '/owner/branches' && c.method === 'get') return { data: { items: branches, page: 0, size: 100, totalItems: 2, totalPages: 1 } };
    return undefined;
  });

const branches = [
  { id: 11, gymId: 7, name: 'Kothrud', address: '12 MG Road', city: 'Pune', status: 'ACTIVE' },
  { id: 12, gymId: 7, name: 'Baner', city: 'Pune', status: 'ACTIVE', latitude: 18.559, longitude: 73.7868 },
];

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

describe('branch location for directions (D52)', () => {
  const putLocation = (adapter: ReturnType<typeof useServer>) => adapter.mock.calls.find(([c]) => c.method === 'put' && c.url === '/owner/branches/11/location');

  it('lists each branch with its location state and saves the phone’s current location', async () => {
    const user = userEvent.setup();
    const getCurrentPosition = vi.fn((ok: PositionCallback) =>
      ok({ coords: { latitude: 18.5204303, longitude: 73.8567437, accuracy: 12 } } as GeolocationPosition),
    );
    Object.defineProperty(navigator, 'geolocation', { value: { getCurrentPosition }, configurable: true });
    const adapter = serverFor(empty, (c) =>
      c.method === 'put' && c.url === '/owner/branches/11/location' ? { data: { ...branches[0], latitude: 18.52043, longitude: 73.856744 } } : undefined,
    );
    renderEditor();

    const list = (await screen.findByText('Kothrud')).closest('ul')! as HTMLElement;
    expect(within(list).getByText('Address search only')).toBeInTheDocument();
    expect(within(list).getByText('Exact location set')).toBeInTheDocument();
    expect(within(list).getAllByRole('link', { name: 'Test directions' })).toHaveLength(2);

    await user.click(within(list).getByRole('button', { name: /Set location/ }));
    const sheet = await screen.findByRole('dialog');
    await user.click(within(sheet).getByRole('button', { name: /Use my current location/ }));
    expect(await within(sheet).findByText('Location found (accurate to about 12 m)')).toBeInTheDocument();
    expect(within(sheet).getByText('18.52043, 73.856744')).toBeInTheDocument();
    await user.click(within(sheet).getByRole('button', { name: 'Save location' }));

    await waitFor(() => expect(putLocation(adapter)).toBeTruthy());
    expect(JSON.parse(putLocation(adapter)![0].data as string)).toEqual({ latitude: 18.52043, longitude: 73.856744, mapUrl: '' });
  });

  it('takes a Google Maps link and refuses other sites', async () => {
    const user = userEvent.setup();
    const adapter = serverFor(empty, (c) =>
      c.method === 'put' && c.url === '/owner/branches/11/location' ? { data: { ...branches[0], mapUrl: 'https://maps.app.goo.gl/Ab12' } } : undefined,
    );
    renderEditor();

    await user.click(await screen.findByRole('button', { name: /Set location/ }));
    const sheet = await screen.findByRole('dialog');
    const link = within(sheet).getByLabelText(/Google Maps link/);
    fireEvent.change(link, { target: { value: 'https://evil.example/maps' } });
    await user.click(within(sheet).getByRole('button', { name: 'Save location' }));
    expect(await within(sheet).findByText(/Paste a Google Maps link/)).toBeInTheDocument();
    expect(putLocation(adapter)).toBeUndefined();

    fireEvent.change(link, { target: { value: 'https://maps.app.goo.gl/Ab12' } });
    await user.click(within(sheet).getByRole('button', { name: 'Save location' }));
    await waitFor(() => expect(putLocation(adapter)).toBeTruthy());
    expect(JSON.parse(putLocation(adapter)![0].data as string)).toEqual({ latitude: null, longitude: null, mapUrl: 'https://maps.app.goo.gl/Ab12' });
  });
});

describe('punch-in area (#2, D69)', () => {
  it('turns the area on for a branch with an exact location, with the chosen distance', async () => {
    const user = userEvent.setup();
    const adapter = serverFor(empty, (c) =>
      c.method === 'put' && c.url === '/owner/branches/12/location' ? { data: { ...branches[1], geofenceEnabled: true, geofenceRadiusM: 300 } } : undefined,
    );
    renderEditor();

    const row = (await screen.findByText('Baner')).closest('li')! as HTMLElement;
    await user.click(within(row).getByRole('button', { name: /Change/ }));
    const sheet = await screen.findByRole('dialog');
    await user.click(within(sheet).getByRole('switch'));
    fireEvent.mouseDown(within(sheet).getByRole('combobox', { name: 'Distance from the branch' }));
    await user.click(await screen.findByTitle('300 m'));
    await user.click(within(sheet).getByRole('button', { name: 'Save location' }));

    const put = () => adapter.mock.calls.find(([c]) => c.method === 'put' && c.url === '/owner/branches/12/location');
    await waitFor(() => expect(put()).toBeTruthy());
    expect(JSON.parse(put()![0].data as string)).toMatchObject({ latitude: 18.559, longitude: 73.7868, geofenceEnabled: true, geofenceRadiusM: 300 });
  });

  it('cannot turn the area on before the branch has an exact location', async () => {
    const user = userEvent.setup();
    serverFor(empty, () => undefined);
    renderEditor();

    const row = (await screen.findByText('Kothrud')).closest('li')! as HTMLElement;
    await user.click(within(row).getByRole('button', { name: /Set location/ }));
    const sheet = await screen.findByRole('dialog');
    expect(within(sheet).getByRole('switch')).toBeDisabled();
    expect(within(sheet).getByText(/Set the exact location above first/)).toBeInTheDocument();
  });
});

describe('branchAddress', () => {
  it('joins address and city without repeating the city', () => {
    expect(branchAddress({ address: '12 MG Road', city: 'Pune' })).toBe('12 MG Road, Pune');
    expect(branchAddress({ address: 'Main Road, Pune', city: 'Pune' })).toBe('Main Road, Pune');
    expect(branchAddress({ address: ' ', city: 'Pune' })).toBe('Pune');
    expect(branchAddress({})).toBe('');
  });
});
