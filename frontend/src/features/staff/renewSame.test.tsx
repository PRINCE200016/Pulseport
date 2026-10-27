import { describe, expect, it } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { body, page, renderStaff, useServer } from '../../test/staffServer';
import { isoToday } from '../../utils/format';

const LONG = { timeout: 15_000 };
const row = { memberId: 1, membershipId: 9, fullName: 'Rahul Sharma', phone: '9000000001', planName: 'Monthly', daysLeft: 2, endDate: isoToday() };
const preview = { planId: 31, planName: 'Monthly', price: 1500, startDate: '2026-11-01', endDate: '2026-11-30' };
const member = { id: 1, fullName: 'Rahul Sharma', branchId: 11, status: 'ACTIVE' };

const openQuickRenew = async () => {
  fireEvent.click(await screen.findByRole('button', { name: 'Renew Rahul Sharma on the same plan' }, LONG));
  return screen.findByRole('dialog', { name: 'Renew Rahul Sharma' }, LONG);
};

describe('renew same plan (#9)', () => {
  it('shows the plan, price and dates and renews in one tap at the plan price, sending no amount, paid in cash', async () => {
    let sent: unknown = null;
    useServer((c) => {
      if (c.url === '/manage/renewals-due') return { data: page([row]) };
      if (c.url === '/manage/members/1/memberships/renew-same/preview') return { data: preview };
      if (c.url === '/manage/members/1/memberships/renew-same' && c.method === 'post') {
        sent = body(c);
        return { status: 201, data: { id: 10, planName: 'Monthly', startDate: preview.startDate, endDate: preview.endDate } };
      }
      return undefined;
    }, []);
    renderStaff('BRANCH_ADMIN', '/branch/renewals');

    const sheet = await openQuickRenew();
    expect(await within(sheet).findByText('Monthly', {}, LONG)).toBeInTheDocument();
    expect(within(sheet).getByText(/1 Nov.* to .*30 Nov/)).toBeInTheDocument();
    await waitFor(() => expect((within(sheet).getByLabelText(/^Amount paid/) as HTMLInputElement).value.replace(/[^0-9.]/g, '')).toBe('1500'));
    fireEvent.click(await screen.findByRole('button', { name: /Renew for ₹1,500/ }));
    await waitFor(() => expect(sent).toEqual({ paymentMode: 'CASH' }));
  });

  it('sends the amount only when staff changed it', async () => {
    let sent: unknown = null;
    useServer((c) => {
      if (c.url === '/manage/renewals-due') return { data: page([row]) };
      if (c.url === '/manage/members/1/memberships/renew-same/preview') return { data: preview };
      if (c.url === '/manage/members/1/memberships/renew-same' && c.method === 'post') {
        sent = body(c);
        return { status: 201, data: { id: 10, endDate: preview.endDate } };
      }
      return undefined;
    }, []);
    renderStaff('BRANCH_ADMIN', '/branch/renewals');

    const sheet = await openQuickRenew();
    const amount = await within(sheet).findByLabelText(/^Amount paid/, {}, LONG);
    fireEvent.change(amount, { target: { value: '1200' } });
    // How it was paid (#4): Cash is chosen; staff pick UPI
    fireEvent.mouseDown(within(sheet).getByRole('combobox', { name: /^Paid by/ }));
    fireEvent.click(await screen.findByTitle('UPI'));
    fireEvent.click(await screen.findByRole('button', { name: /Renew for ₹1,200/ }));
    await waitFor(() => expect(sent).toEqual({ amount: 1200, paymentMode: 'UPI' }));
  });

  it('opens the full Renew sheet when the plan is no longer offered', async () => {
    useServer((c) => {
      if (c.url === '/manage/renewals-due') return { data: page([row]) };
      if (c.url === '/manage/members/1/memberships/renew-same/preview') {
        return {
          status: 422,
          data: { success: false, errorCode: 'INVALID_STATUS_TRANSITION', message: 'The plan Monthly is no longer offered; choose a plan' },
        };
      }
      if (c.url === '/manage/members/1') return { data: member };
      if (c.url === '/manage/membership-plans') return { data: page([{ id: 32, name: 'Quarterly', durationDays: 90, price: 4000, active: true }]) };
      return undefined;
    }, []);
    renderStaff('BRANCH_ADMIN', '/branch/renewals');

    fireEvent.click(await screen.findByRole('button', { name: 'Renew Rahul Sharma on the same plan' }, LONG));
    expect(await screen.findByText('The plan Monthly is no longer offered; choose a plan', {}, LONG)).toBeInTheDocument();
    const full = await screen.findByRole('dialog', { name: 'Renew Rahul Sharma' }, LONG);
    expect(await within(full).findByRole('combobox', { name: 'Membership plan' }, LONG)).toBeInTheDocument();
  });

  it('"Other plan" on the row opens the full Renew sheet', async () => {
    useServer((c) => {
      if (c.url === '/manage/renewals-due') return { data: page([row]) };
      if (c.url === '/manage/members/1') return { data: member };
      if (c.url === '/manage/membership-plans') return { data: page([]) };
      return undefined;
    }, []);
    renderStaff('BRANCH_ADMIN', '/branch/renewals');

    fireEvent.click(await screen.findByRole('button', { name: 'Renew Rahul Sharma on another plan' }, LONG));
    const full = await screen.findByRole('dialog', { name: 'Renew Rahul Sharma' }, LONG);
    expect(await within(full).findByRole('combobox', { name: 'Membership plan' }, LONG)).toBeInTheDocument();
  });
});
