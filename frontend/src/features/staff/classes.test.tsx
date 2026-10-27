import { describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { body, renderStaff, useServer } from '../../test/staffServer';
import { isoToday } from '../../utils/format';

vi.setConfig({ testTimeout: 60_000 });

const today = isoToday();
const occurrence = { classId: 1, name: 'Zumba', branchName: 'Kothrud', trainerName: 'Neha', date: today, startTime: '07:00:00', durationMinutes: 60, capacity: 10, booked: 10, waitlisted: 2 };

describe('staff classes (M7.6)', () => {
  it('shows this week with counts and marks attendance on the roster', async () => {
    const marks: Record<string, unknown>[] = [];
    useServer((config) => {
      if (config.url === '/manage/classes/week') return { data: [occurrence] };
      if (config.url === '/manage/classes/1/roster')
        return {
          data: {
            occurrence,
            bookings: [
              { id: 5, memberName: 'Rahul Sharma', memberCode: 'GYM0001-M0042', status: 'BOOKED', waitlistPosition: 0 },
              { id: 6, memberName: 'Isha Joshi', memberCode: 'GYM0001-M0005', status: 'WAITLISTED', waitlistPosition: 1 },
            ],
          },
        };
      if (config.url === '/manage/class-bookings/5') {
        marks.push(body(config));
        return { data: { id: 5, status: 'ATTENDED' } };
      }
    }, ['CLASSES']);
    renderStaff('BRANCH_ADMIN', '/branch/classes');
    expect(await screen.findByText('10/10 booked', {}, { timeout: 15_000 })).toBeInTheDocument();
    expect(screen.getByText(/2 waiting/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Zumba/ }));
    const sheet = await screen.findByRole('dialog');
    expect(await within(sheet).findByText(/Waitlist #1/)).toBeInTheDocument();
    fireEvent.click(within(sheet).getAllByRole('button', { name: 'Attended' })[0]);
    await waitFor(() => expect(marks).toEqual([{ status: 'ATTENDED' }]));
  });
});
