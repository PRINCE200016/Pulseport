import { describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor } from '@testing-library/react';
import { body, page, renderStaff, useServer } from '../../test/staffServer';

vi.setConfig({ testTimeout: 60_000 });

const referral = {
  id: 1,
  referrerName: 'Isha Joshi',
  referrerCode: 'GYM0001-M0005',
  referredName: 'Rahul Sharma',
  referredStatus: 'ACTIVE',
  status: 'REWARDED',
  rewardDays: 7,
  createdAt: '2026-10-20T10:00:00Z',
};

describe('staff referrals (M7.8)', () => {
  it('shows totals and the list, and lets the owner change the reward', async () => {
    const saved: Record<string, unknown>[] = [];
    useServer((config) => {
      if (config.url === '/manage/referrals/summary') return { data: { rewardDays: 7, total: 3, pending: 1, joined: 2, daysGiven: 14 } };
      if (config.url === '/manage/referrals') return { data: page([referral]) };
      if (config.url === '/owner/referral-settings') {
        saved.push(body(config));
        return { data: { rewardDays: 0, total: 3, pending: 1, joined: 2, daysGiven: 14 } };
      }
    }, ['REFERRALS']);
    renderStaff('GYM_OWNER', '/owner/referrals');
    expect(await screen.findByText('Rahul Sharma')).toBeInTheDocument();
    expect(screen.getByText('Reward given')).toBeInTheDocument();
    expect(screen.getByText(/by Isha Joshi GYM0001-M0005/)).toBeInTheDocument();
    expect(screen.getByText('Members get 7 free days for each friend you approve.')).toBeInTheDocument();

    const input = screen.getByLabelText('Free days per approved friend');
    fireEvent.change(input, { target: { value: '0' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save reward' }));
    await waitFor(() => expect(saved).toEqual([{ rewardDays: 0 }]));
    expect(await screen.findByText('Rewards are off. Members can still share their link.')).toBeInTheDocument();
  });

  it('branch admins see the reward but cannot change it', async () => {
    useServer((config) => {
      if (config.url === '/manage/referrals/summary') return { data: { rewardDays: 0, total: 0, pending: 0, joined: 0, daysGiven: 0 } };
      if (config.url === '/manage/referrals') return { data: page([]) };
    }, ['REFERRALS']);
    renderStaff('BRANCH_ADMIN', '/branch/referrals');
    expect(await screen.findByText('No referrals yet')).toBeInTheDocument();
    expect(screen.getByText('Rewards are off. Members can still share their link.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Save reward' })).not.toBeInTheDocument();
  });
});
