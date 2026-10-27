import { describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { body, renderStaff, useServer } from '../../test/staffServer';
import { isoToday } from '../../utils/format';
import { addDays } from './api';

vi.setConfig({ testTimeout: 60_000 });

const today = isoToday();
const member = {
  id: 42, memberCode: 'GYM0001-M0042', fullName: 'Rahul Sharma', status: 'ACTIVE', branchId: 11, branchName: 'Kothrud',
  membershipState: 'ACTIVE', paidUntil: addDays(today, 20),
  currentMembership: { id: 3, planName: 'Monthly', startDate: addDays(today, -10), endDate: addDays(today, 20), daysLeft: 20 },
};

describe('membership freeze (M7.4)', () => {
  it('freezes from the member menu and sends days, start and reason', async () => {
    let sent: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/manage/members/42') return { data: member };
      if (config.url === '/manage/members/42/freeze') {
        sent = body(config);
        return { status: 201, data: { id: 1, state: 'RUNNING', membershipEnd: addDays(today, 35), daysReturned: 0 } };
      }
    }, ['FREEZE']);
    renderStaff('GYM_OWNER', '/owner/members/42/freeze');
    const sheet = await screen.findByRole('dialog', { name: 'Freeze Rahul Sharma' }, { timeout: 15_000 });
    expect(within(sheet).getByText(`New end date: ${new Intl.DateTimeFormat('en-IN', { weekday: 'short', day: 'numeric', month: 'short' }).format(new Date(addDays(today, 35)))}`)).toBeInTheDocument();
    fireEvent.change(within(sheet).getByLabelText('Reason'), { target: { value: 'Travelling to Delhi' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Freeze' }));
    await waitFor(() => expect(sent).not.toBeNull());
    expect(sent).toEqual({ days: 15, startDate: today, reason: 'Travelling to Delhi' });
  });

  it('shows the running freeze and ends it', async () => {
    let ended = false;
    useServer((config) => {
      if (config.url === '/manage/members/42')
        return { data: { ...member, freeze: { id: 1, state: 'RUNNING', startDate: today, endDate: addDays(today, 9), reason: 'Injury' } } };
      if (config.url === '/manage/members/42/unfreeze') {
        ended = true;
        return { data: { id: 1, state: 'ENDED', daysReturned: 10 } };
      }
    }, ['FREEZE']);
    renderStaff('GYM_OWNER', '/owner/members/42');
    expect(await screen.findByText(/^Frozen until/)).toBeInTheDocument();
    expect(screen.getByText('Injury')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'End freeze' }));
    await waitFor(() => expect(ended).toBe(true));
  });
});
