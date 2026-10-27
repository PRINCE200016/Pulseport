import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { Route } from 'react-router-dom';
import { App as AntdApp } from 'antd';
import { type InternalAxiosRequestConfig } from 'axios';
import { apiClient } from '../../api/axios';
import { renderAt, signIn } from '../../test/render';
import '../../i18n/strings/member';
import ClassesPage from './pages/ClassesPage';
import { formatDay, isoToday } from '../../utils/format';
import { addDays } from '../staff/api';

vi.setConfig({ testTimeout: 45_000 });

const today = isoToday();
const zumba = { classId: 1, name: 'Zumba', branchName: 'Kothrud', trainerName: 'Neha', date: today, startTime: '23:30:00', durationMinutes: 60, capacity: 20, booked: 12, waitlisted: 0, canCancel: false };
const yoga = { classId: 2, name: 'Yoga', branchName: 'Kothrud', date: today, startTime: '23:45:00', durationMinutes: 45, capacity: 10, booked: 10, waitlisted: 2, canCancel: false };
const hiit = { classId: 3, name: 'HIIT', branchName: 'Kothrud', date: today, startTime: '23:50:00', durationMinutes: 30, capacity: 10, booked: 5, waitlisted: 0, myBookingId: 77, myStatus: 'BOOKED', canCancel: true };

const serve = (handler: (c: InternalAxiosRequestConfig) => unknown) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => ({ status: 200, statusText: '', headers: {}, config, data: { success: true, data: handler(config) } }));
  apiClient.defaults.adapter = adapter;
  return adapter;
};

describe('member classes (M7.6)', () => {
  beforeEach(() => signIn('MEMBER'));

  it('books a class with places, joins the waitlist of a full one and cancels a booking', async () => {
    const adapter = serve((c) => {
      if (c.url === '/me/classes') return [zumba, yoga, hiit];
      if (c.url?.endsWith('/book')) return { id: 9, status: c.url.includes('/2/') ? 'WAITLISTED' : 'BOOKED', waitlistPosition: 3 };
      if (c.url?.endsWith('/cancel')) return { id: 77, status: 'CANCELLED' };
    });
    renderAt('/app/classes', <Route path="/app/classes" element={<AntdApp><ClassesPage /></AntdApp>} />);
    const zumbaCard = (await screen.findByText('Zumba')).closest('li')!;
    expect(within(zumbaCard).getByText('8 places left')).toBeInTheDocument();
    fireEvent.click(within(zumbaCard).getByRole('button', { name: 'Book' }));

    const yogaCard = screen.getByText('Yoga').closest('li')!;
    expect(within(yogaCard).getByText('Full')).toBeInTheDocument();
    fireEvent.click(within(yogaCard).getByRole('button', { name: 'Join waitlist' }));

    const hiitCard = screen.getByText('HIIT').closest('li')!;
    expect(within(hiitCard).getByText('Booked')).toBeInTheDocument();
    fireEvent.click(within(hiitCard).getByRole('button', { name: 'Cancel' }));

    await waitFor(() => expect(adapter.mock.calls.filter(([c]) => c.method === 'post')).toHaveLength(3));
    const posts = adapter.mock.calls.filter(([c]) => c.method === 'post').map(([c]) => c.url);
    expect(posts).toEqual(['/me/classes/1/book', '/me/classes/2/book', '/me/class-bookings/77/cancel']);
    expect(JSON.parse(adapter.mock.calls.find(([c]) => c.url === '/me/classes/1/book')![0].data as string)).toEqual({ date: today });
  });

  it('offers no booking on frozen days and books again after the freeze (#5)', async () => {
    const frozenUntil = addDays(today, 2);
    const after = { ...zumba, classId: 4, name: 'Pilates', date: addDays(today, 3) };
    serve((c) => {
      if (c.url === '/me/classes') return [zumba, after];
      if (c.url === '/me/membership') return { frozenFrom: addDays(today, -1), frozenUntil };
    });
    renderAt('/app/classes', <Route path="/app/classes" element={<AntdApp><ClassesPage /></AntdApp>} />);
    const zumbaCard = (await screen.findByText('Zumba', {}, { timeout: 15_000 })).closest('li')!;
    expect(await within(zumbaCard).findByText(`Membership frozen until ${formatDay(frozenUntil)}`)).toBeInTheDocument();
    expect(within(zumbaCard).getByRole('button', { name: 'Book' })).toBeDisabled();
    const pilatesCard = screen.getByText('Pilates').closest('li')!;
    expect(within(pilatesCard).getByRole('button', { name: 'Book' })).toBeEnabled();
  });
});
