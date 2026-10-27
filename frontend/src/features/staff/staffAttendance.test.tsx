import { describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { body, renderStaff, useServer } from '../../test/staffServer';
import { isoToday } from '../../utils/format';

vi.setConfig({ testTimeout: 60_000 });

const today = isoToday();
const sunita = {
  id: 7, branchId: 11, branchName: 'Kothrud', staffType: 'RECEPTION', name: 'Sunita Devi', phone: '9876501234', monthlySalary: 15000,
  active: true,
};
const payroll = {
  month: today.slice(0, 7),
  staff: [
    {
      staffId: 7, name: 'Sunita Devi', staffType: 'RECEPTION', branchName: 'Kothrud', active: true, monthlySalary: 15000, daysInMonth: 31,
      countedDays: 23, present: 20, halfDays: 1, paidLeave: 1, unpaidLeave: 0, weeklyOffs: 1, unmarked: 0, payableDays: 22.5, hours: 160,
      salaryDue: 10887.1,
    },
  ],
  totalSalary: 15000,
  totalDue: 10887.1,
};

describe('staff attendance (M7.9)', () => {
  it('checks a staff member in from today\'s list', async () => {
    let checkedIn = false;
    useServer((config) => {
      if (config.url === '/manage/staff-members') return { data: [checkedIn ? { ...sunita, todayStatus: 'PRESENT', todayCheckIn: new Date().toISOString() } : sunita] };
      if (config.url === '/manage/staff-members/7/check-in') {
        checkedIn = true;
        return { data: { staffId: 7, date: today, status: 'PRESENT', checkIn: new Date().toISOString() } };
      }
    }, ['STAFF_ATTENDANCE']);
    renderStaff('BRANCH_ADMIN', '/branch/staff-attendance');
    expect(await screen.findByText('Sunita Devi', {}, { timeout: 15_000 })).toBeInTheDocument();
    expect(screen.getByText('Not marked')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Check in' }));
    await waitFor(() => expect(checkedIn).toBe(true));
    expect(await screen.findByRole('button', { name: 'Check out' })).toBeInTheDocument();
    // Branch admins never see the payroll tab
    expect(screen.queryByText('Payroll')).not.toBeInTheDocument();
  });

  it('marks paid leave for today', async () => {
    let sent: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/manage/staff-members') return { data: [sunita] };
      if (config.url === `/manage/staff-members/7/days/${today}` && config.method === 'put') {
        sent = body(config);
        return { data: { staffId: 7, date: today, status: 'PAID_LEAVE' } };
      }
    }, ['STAFF_ATTENDANCE']);
    renderStaff('GYM_OWNER', '/owner/staff-attendance');
    fireEvent.click(await screen.findByRole('button', { name: 'Mark half day or leave for Sunita Devi' }, { timeout: 15_000 }));
    fireEvent.click(await screen.findByText('Paid leave'));
    await waitFor(() => expect(sent).toEqual({ status: 'PAID_LEAVE' }));
  });

  it('shows the owner the month\'s payroll with salary due', async () => {
    useServer((config) => {
      if (config.url === '/manage/staff-members') return { data: [sunita] };
      if (config.url === '/owner/staff-payroll') return { data: payroll };
    }, ['STAFF_ATTENDANCE']);
    renderStaff('GYM_OWNER', '/owner/staff-attendance?tab=payroll');
    expect(await screen.findByText(/20 present · 1 half days · 1 paid leave/, {}, { timeout: 15_000 })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Download Excel/ })).toBeInTheDocument();
  });

  it('adds a staff member with salary and weekly off', async () => {
    let sent: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/manage/staff-members') return { data: [] };
      if (config.url === '/owner/branches') return { data: { items: [{ id: 11, name: 'Kothrud', status: 'ACTIVE' }], page: 0, size: 100, totalItems: 1, totalPages: 1 } };
      if (config.url === '/owner/staff-members' && config.method === 'post') {
        sent = body(config);
        return { status: 201, data: { ...sunita, id: 8 } };
      }
    }, ['STAFF_ATTENDANCE']);
    renderStaff('GYM_OWNER', '/owner/staff-attendance/new');
    const sheet = await screen.findByRole('dialog', { name: 'Add staff' }, { timeout: 15_000 });
    fireEvent.mouseDown(await within(sheet).findByRole('combobox', { name: 'Branch' }, { timeout: 15_000 }));
    fireEvent.click(await screen.findByTitle('Kothrud'));
    fireEvent.change(within(sheet).getByLabelText('Name'), { target: { value: 'Raju' } });
    fireEvent.change(within(sheet).getByLabelText('Monthly salary'), { target: { value: '12000' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(sent).not.toBeNull());
    expect(sent).toMatchObject({ branchId: 11, staffType: 'RECEPTION', name: 'Raju', monthlySalary: 12000 });
  });
});
