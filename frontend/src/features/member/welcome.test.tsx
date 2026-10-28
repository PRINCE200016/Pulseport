import { describe, expect, it, vi } from 'vitest';
import { configure, render, screen, within, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import '../../i18n/i18n';
import '../../i18n/strings/member';
import { apiClient } from '../../api/axios';
import { directionsUrl, mapsUrl, openNow, whatsappUrl } from '../../components/welcome/GymWelcome';
import { joinRoutes } from './routes';

configure({ asyncUtilTimeout: 10000 });
vi.setConfig({ testTimeout: 45_000 });
// jsdom has no scrolling
window.scrollTo = vi.fn();

const week = (sunday: { closed: boolean; opens?: string; closes?: string } = { closed: true }) => [
  ...['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'].map((day) => ({ day, closed: false, opens: '06:00', closes: '22:00' })),
  { day: 'SUN', ...sunday },
];

const page = {
  gymCode: 'GYM0007',
  logoUrl: 'https://res.cloudinary.com/x/logo.png',
  tagline: "Pune's friendliest strength gym",
  about: 'Since 2015.',
  welcomeMessage: 'Welcome to the family!',
  facilities: ['CARDIO', 'STEAM_SAUNA'],
  openingHours: week(),
  branchAddress: '12 MG Road, Pune',
  branchPhone: '9876500001',
  whatsapp: '9876543210',
  instagram: 'irontemple',
  website: 'https://irontemple.in',
  offer: { title: 'Diwali offer', details: '20% off yearly plans', endsOn: '2026-11-05' },
  photos: [
    { url: 'https://res.cloudinary.com/x/1.jpg', caption: 'Cardio floor' },
    { url: 'https://res.cloudinary.com/x/2.jpg', caption: 'Steam room' },
  ],
  plans: [
    { name: 'Monthly', durationDays: 30, price: 1500, accessType: 'ALL_BRANCHES', description: 'Train any time', benefits: ['Locker', 'Diet plan'] },
    { name: 'Yearly', durationDays: 365, accessType: 'ALL_BRANCHES' },
  ],
};

const useServer = (data: unknown) => {
  apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    if (config.url === '/public/join/tok') return { status: 200, data: { success: true, data }, headers: {}, config, statusText: '' };
    const response = { status: 404, data: { success: false, errorCode: 'NOT_FOUND' }, headers: {}, config, statusText: '' };
    throw new AxiosError('failed', '404', config, null, response);
  });
};

const renderJoin = () => {
  const router = createMemoryRouter(joinRoutes, { initialEntries: ['/join/tok'] });
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AntdApp>
        <RouterProvider router={router} />
      </AntdApp>
    </QueryClientProvider>,
  );
  return router;
};

describe('welcome page helpers', () => {
  it('knows whether the gym is open now', () => {
    const monday10am = new Date(2026, 9, 12, 10, 0);
    const monday11pm = new Date(2026, 9, 12, 23, 0);
    const sunday = new Date(2026, 9, 18, 10, 0);
    expect(openNow(week(), monday10am)?.open).toBe(true);
    expect(openNow(week(), monday11pm)?.open).toBe(false);
    expect(openNow(week(), sunday)).toMatchObject({ open: false, today: { day: 'SUN', closed: true } });
    expect(openNow([], monday10am)).toBeNull();
  });

  it('builds the map and WhatsApp links', () => {
    expect(mapsUrl('Iron Temple', '12 MG Road, Pune')).toBe(
      'https://www.google.com/maps/search/?api=1&query=Iron%20Temple%2C%2012%20MG%20Road%2C%20Pune',
    );
    expect(whatsappUrl('9876543210', 'Iron Temple', 'Hi {gym}')).toBe('https://wa.me/919876543210?text=Hi%20Iron%20Temple');
  });

  it('directions navigate to the exact location, else the owner’s link, else an address search (D52)', () => {
    const base = { gymName: 'Iron Temple', address: '12 MG Road, Pune' };
    expect(directionsUrl({ ...base, latitude: 18.52043, longitude: 73.856744, mapUrl: 'https://maps.app.goo.gl/x' })).toBe(
      'https://www.google.com/maps/dir/?api=1&destination=18.52043,73.856744',
    );
    expect(directionsUrl({ ...base, mapUrl: 'https://maps.app.goo.gl/x' })).toBe('https://maps.app.goo.gl/x');
    expect(directionsUrl(base)).toBe(mapsUrl('Iron Temple', '12 MG Road, Pune'));
    // Only the gym name would search for any gym of that name
    expect(directionsUrl({ gymName: 'Iron Temple' })).toBeUndefined();
  });
});

describe('branch QR welcome page', () => {
  it('shows the gym page first, then the join form on Join; Back returns to the page', async () => {
    const user = userEvent.setup();
    useServer({ gymName: 'Iron Temple', branchName: 'Kothrud', branchCity: 'Pune', acceptingRegistrations: true, page });
    const router = renderJoin();

    const welcome = await screen.findByRole('article', { name: 'Welcome to Iron Temple' });
    expect(within(welcome).getByRole('heading', { name: 'Iron Temple' })).toBeInTheDocument();
    expect(within(welcome).getByText("Pune's friendliest strength gym")).toBeInTheDocument();
    expect(within(welcome).getByText('Diwali offer')).toBeInTheDocument();
    expect(within(welcome).getByText('Steam & sauna')).toBeInTheDocument();
    expect(within(welcome).getByText('Ask at the desk')).toBeInTheDocument();
    // Plan description and benefits (D47)
    expect(within(welcome).getByText('Train any time')).toBeInTheDocument();
    expect(within(welcome).getByText('Diet plan')).toBeInTheDocument();
    expect(within(welcome).getByRole('link', { name: /WhatsApp/ })).toHaveAttribute('href', expect.stringContaining('https://wa.me/919876543210'));
    expect(within(welcome).getByRole('link', { name: /Call/ })).toHaveAttribute('href', 'tel:+919876500001');
    expect(within(welcome).getByRole('link', { name: /Website/ })).toHaveAttribute('rel', 'noopener noreferrer nofollow');
    expect(within(welcome).getByRole('link', { name: 'Own a gym? See SYNO' })).toHaveAttribute('href', '/?ref=GYM0007');
    expect(within(welcome).getByRole('img', { name: 'Steam room' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Join Iron Temple/ }));
    expect(await screen.findByLabelText(/Full name/)).toBeInTheDocument();
    expect(router.state.location.search).toBe('?step=form');

    await router.navigate(-1);
    expect(await screen.findByRole('article', { name: 'Welcome to Iron Temple' })).toBeInTheDocument();
  });

  it('keeps the referral code from ?ref through the form and sends it with the registration (M7.8)', async () => {
    const user = userEvent.setup();
    useServer({ gymName: 'Iron Temple', branchName: 'Kothrud', branchCity: 'Pune', acceptingRegistrations: true, page });
    const adapter = apiClient.defaults.adapter as ReturnType<typeof vi.fn>;
    const router = createMemoryRouter(joinRoutes, { initialEntries: ['/join/tok?ref=K7M2QX9P'] });
    render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <AntdApp>
          <RouterProvider router={router} />
        </AntdApp>
      </QueryClientProvider>,
    );
    await user.click(await screen.findByRole('button', { name: /Join Iron Temple/ }));
    expect(new URLSearchParams(router.state.location.search).get('ref')).toBe('K7M2QX9P');
    await user.type(await screen.findByLabelText(/Full name/), 'Rahul Sharma');
    await user.type(screen.getByLabelText(/Mobile number/), '9876543210');
    await user.type(screen.getByLabelText(/^Email/), 'rahul@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'Secret#123');
    await user.click(screen.getByRole('checkbox'));
    await user.click(screen.getAllByRole('button', { name: /Join Iron Temple/ }).at(-1)!);
    await waitFor(() => expect(adapter.mock.calls.some(([c]) => c.method === 'post')).toBe(true));
    const posted = adapter.mock.calls.map(([c]) => c).find((c) => c.method === 'post')!;
    expect(JSON.parse(posted.data as string)).toMatchObject({ fullName: 'Rahul Sharma', ref: 'K7M2QX9P' });
  });

  it('Directions go to the branch location the owner set, and are hidden without any location (D52)', async () => {
    useServer({
      gymName: 'Iron Temple',
      branchName: 'Kothrud',
      acceptingRegistrations: true,
      page: { ...page, branchLatitude: 18.52043, branchLongitude: 73.856744 },
    });
    renderJoin();
    const welcome = await screen.findByRole('article', { name: 'Welcome to Iron Temple' });
    const route = 'https://www.google.com/maps/dir/?api=1&destination=18.52043,73.856744';
    expect(within(welcome).getByRole('link', { name: /^Directions/ })).toHaveAttribute('href', route);
    expect(within(welcome).getByRole('link', { name: /Get directions/ })).toHaveAttribute('href', route);
  });

  it('hides Directions when the branch has neither a location nor an address', async () => {
    useServer({ gymName: 'Iron Temple', branchName: 'Kothrud', acceptingRegistrations: true, page: { ...page, branchAddress: undefined } });
    renderJoin();
    const welcome = await screen.findByRole('article', { name: 'Welcome to Iron Temple' });
    expect(within(welcome).queryByRole('link', { name: /Directions/ })).not.toBeInTheDocument();
  });

  it('goes straight to the form when the API sends no page (older backend)', async () => {
    useServer({ gymName: 'Iron Temple', branchName: 'Kothrud', acceptingRegistrations: true });
    renderJoin();
    expect(await screen.findByLabelText(/Full name/)).toBeInTheDocument();
  });

  it('a paused gym shows only the not-taking-registrations message', async () => {
    useServer({ gymName: 'Iron Temple', branchName: 'Kothrud', acceptingRegistrations: false, unavailableReason: 'GYM_UNAVAILABLE' });
    renderJoin();
    expect(await screen.findByRole('status')).toBeInTheDocument();
    expect(screen.queryByRole('article')).not.toBeInTheDocument();
  });
});

describe('Want to join? (#18, D79)', () => {
  it('sends an enquiry from the gym page, with the hidden honeypot left empty', async () => {
    const user = userEvent.setup();
    let sent: Record<string, unknown> | null = null;
    apiClient.defaults.adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
      if (config.url === '/public/join/tok/enquiry') {
        sent = JSON.parse(config.data as string);
        return { status: 200, data: { success: true, data: null, message: 'Thank you!' }, headers: {}, config, statusText: '' };
      }
      return {
        status: 200,
        data: { success: true, data: { gymName: 'Iron Temple', branchName: 'Kothrud', acceptingRegistrations: true, acceptingEnquiries: true, page } },
        headers: {},
        config,
        statusText: '',
      };
    });
    renderJoin();
    const form = (await screen.findByRole('heading', { name: 'Want to join?' })).closest('section')!;
    await user.type(within(form).getByLabelText('Your name'), 'Kiran Rao');
    await user.type(within(form).getByLabelText('Phone'), '+91 98765 43210');
    await user.click(within(form).getByRole('button', { name: 'Ask the gym to call me' }));

    expect(await within(form).findByText('Thank you! The gym will contact you soon.')).toBeInTheDocument();
    expect(sent).toEqual({ name: 'Kiran Rao', phone: '+91 98765 43210', website: '' });
  });

  it('is not shown when the branch does not accept enquiries', async () => {
    useServer({ gymName: 'Iron Temple', branchName: 'Kothrud', acceptingRegistrations: true, acceptingEnquiries: false, page });
    renderJoin();
    expect(await screen.findAllByText(/Iron Temple/)).not.toHaveLength(0);
    expect(screen.queryByRole('heading', { name: 'Want to join?' })).not.toBeInTheDocument();
  });
});
