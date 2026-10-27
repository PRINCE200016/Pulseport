import { describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import { renderStaff, useServer } from '../../test/staffServer';
import { isoToday } from '../../utils/format';

vi.setConfig({ testTimeout: 60_000 });

const today = isoToday();
const dashboard = {
  month: today.slice(0, 7), asOf: today, total: 45000, memberships: 39000, pt: 6000, sales: 21, previousTotal: 40000, previousToDate: 36000,
  changePercent: 25, activeMembers: 150, averagePerMember: 300, days: [{ date: today, memberships: 3000, pt: 0, total: 3000 }],
  trend: [{ month: today.slice(0, 7), memberships: 39000, pt: 6000, total: 45000 }],
  branches: [
    { branchId: 11, branchName: 'Kothrud', sales: 14, memberships: 26000, pt: 6000, total: 32000 },
    { branchId: 12, branchName: 'Baner', sales: 7, memberships: 13000, pt: 0, total: 13000 },
  ],
  plans: [{ planId: 3, planName: 'Monthly', sold: 12, amount: 14400 }],
  duesMembers: 9, duesAmount: 10800, duePlans: [{ planId: 3, planName: 'Monthly', members: 9, price: 1200, amount: 10800 }],
};

describe('money dashboard (M7.10)', () => {
  it('shows collected, change, branches, best plans and dues', async () => {
    useServer((config) => {
      if (config.url === '/owner/money') return { data: dashboard };
    }, ['MONEY_DASHBOARD']);
    renderStaff('GYM_OWNER', '/owner/money');
    expect(await screen.findByText('+25%', {}, { timeout: 15_000 })).toBeInTheDocument();
    expect(screen.getByText('Baner')).toBeInTheDocument();
    expect(screen.getByText('12 sold')).toBeInTheDocument();
    expect(screen.getByText('9 members × ₹1,200')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Download Excel/ })).toBeInTheDocument();
  });

  it('shows the upgrade card when the plan lacks the feature', async () => {
    useServer(() => undefined, ['CLASSES']);
    renderStaff('GYM_OWNER', '/owner/money');
    expect(await screen.findByText('Contact SYNO to upgrade your plan and turn this on.')).toBeInTheDocument();
  });
});
