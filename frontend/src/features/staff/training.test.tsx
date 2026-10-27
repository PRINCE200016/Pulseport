import { describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { body, renderStaff, useServer } from '../../test/staffServer';
import { addDays } from './api';
import { isoToday } from '../../utils/format';

vi.setConfig({ testTimeout: 60_000 });

const today = isoToday();
const trainer = { id: 3, branchId: 11, branchName: 'Kothrud', name: 'Vikram Rao', speciality: 'Strength', commissionPercent: 20, active: true };
const pkg = { id: 5, name: '12 sessions', sessions: 12, validityDays: 45, price: 9000, active: true };
const member = { id: 42, fullName: 'Rahul Sharma', status: 'ACTIVE', branchId: 11, membershipState: 'ACTIVE' };
const sold = {
  id: 9, memberId: 42, packageName: '12 sessions', trainerName: 'Vikram Rao', sessionsTotal: 12, sessionsUsed: 4, sessionsLeft: 8,
  startDate: today, endDate: addDays(today, 44), amount: 9000, status: 'ACTIVE', expired: false,
};

describe('personal training (M7.5)', () => {
  it('lists trainers with their commission', async () => {
    useServer((config) => {
      if (config.url === '/manage/trainers') return { data: [trainer] };
    }, ['PERSONAL_TRAINING']);
    renderStaff('GYM_OWNER', '/owner/training');
    expect(await screen.findByText('Vikram Rao')).toBeInTheDocument();
    expect(screen.getByText('20% commission')).toBeInTheDocument();
  });

  it('shows sessions left on the member and logs a session', async () => {
    let logged = false;
    useServer((config) => {
      if (config.url === '/manage/members/42') return { data: member };
      if (config.url === '/manage/members/42/pt-packages') return { data: [sold] };
      if (config.url === '/manage/members/42/memberships') return { data: [] };
      if (config.url === '/manage/member-pt-packages/9/sessions') {
        logged = true;
        return { data: { ...sold, sessionsUsed: 5, sessionsLeft: 7 } };
      }
    }, ['PERSONAL_TRAINING']);
    renderStaff('GYM_OWNER', '/owner/members/42?tab=membership');
    expect(await screen.findByText('8 of 12 sessions left')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Log session' }));
    await waitFor(() => expect(logged).toBe(true));
  });

  it('sells a package with the price as the default amount', async () => {
    let sent: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/manage/members/42') return { data: member };
      if (config.url === '/manage/members/42/pt-packages' && config.method === 'get') return { data: [] };
      if (config.url === '/manage/members/42/memberships') return { data: [] };
      if (config.url === '/manage/pt-packages') return { data: [pkg] };
      if (config.url === '/manage/trainers') return { data: [trainer] };
      if (config.url === '/manage/members/42/pt-packages' && config.method === 'post') {
        sent = body(config);
        return { status: 201, data: sold };
      }
    }, ['PERSONAL_TRAINING']);
    renderStaff('GYM_OWNER', '/owner/members/42/pt');
    const sheet = await screen.findByRole('dialog', { name: 'Sell PT package to Rahul Sharma' });
    fireEvent.mouseDown(await within(sheet).findByRole('combobox', { name: 'Package' }, { timeout: 15_000 }));
    fireEvent.click(await screen.findByTitle(/^12 sessions · 12 sessions, valid 45 days/));
    await waitFor(() => expect((within(sheet).getByLabelText('Amount') as HTMLInputElement).value.replace(/[^0-9.]/g, '')).toMatch(/^9000/));
    fireEvent.click(within(sheet).getByRole('button', { name: 'Sell PT package' }));
    await waitFor(() => expect(sent).not.toBeNull());
    expect(sent).toMatchObject({ packageId: 5, amount: 9000, startDate: today });
  });

  it('shows the freeze on PT and does not log a session on a frozen day (#5)', async () => {
    useServer((config) => {
      if (config.url === '/manage/members/42') {
        return { data: { ...member, freeze: { id: 1, state: 'RUNNING', startDate: addDays(today, -2), endDate: addDays(today, 5) } } };
      }
      if (config.url === '/manage/members/42/pt-packages') return { data: [sold] };
      if (config.url === '/manage/members/42/memberships') return { data: [] };
    }, ['PERSONAL_TRAINING']);
    renderStaff('GYM_OWNER', '/owner/members/42?tab=membership');
    expect(await screen.findByText(/package dates have moved by the frozen days/, {}, { timeout: 15_000 })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Log session' })).toBeDisabled();
  });

  it('shows the server message when a session falls on a frozen day (#5)', async () => {
    useServer((config) => {
      if (config.url === '/manage/members/42') return { data: member };
      if (config.url === '/manage/members/42/pt-packages') return { data: [sold] };
      if (config.url === '/manage/members/42/memberships') return { data: [] };
      if (config.url === '/manage/member-pt-packages/9/sessions') {
        return { status: 422, data: { success: false, errorCode: 'INVALID_STATUS_TRANSITION', message: 'The membership is frozen on that date' } };
      }
    }, ['PERSONAL_TRAINING']);
    renderStaff('GYM_OWNER', '/owner/members/42?tab=membership');
    fireEvent.click(await screen.findByRole('button', { name: 'Log session' }, { timeout: 15_000 }));
    expect(await screen.findByText('The membership is frozen on that date')).toBeInTheDocument();
  });
});
