import { describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, within } from '@testing-library/react';
import { page, renderStaff, useServer } from '../../test/staffServer';

vi.setConfig({ testTimeout: 60_000 });

describe('Find a member on the staff Home (D63)', () => {
  it('searches by name, phone or code and opens the member', async () => {
    const searched: string[] = [];
    useServer((c) => {
      if (c.url === '/manage/dashboard') return { data: { activeMembers: 40, activityTrend: [], branches: [] } };
      if (c.url === '/manage/renewals-due') return { data: page([]) };
      if (c.url === '/manage/members') {
        searched.push(String(c.params?.search ?? ''));
        return { data: { ...page([{ id: 42, fullName: 'Rahul Sharma', memberCode: 'GYM0007-M0042', phone: '9876543210', branchName: 'Kothrud' }]), totalItems: 7, totalPages: 2 } };
      }
    }, []);
    renderStaff('BRANCH_ADMIN', '/branch');
    const box = await screen.findByRole('textbox', { name: 'Find a member' }, { timeout: 15_000 });
    fireEvent.change(box, { target: { value: 'r' } });
    fireEvent.change(box, { target: { value: '98765' } });
    const result = await screen.findByRole('link', { name: /Rahul Sharma.*GYM0007-M0042 · 9876543210/ }, { timeout: 5_000 });
    expect(result).toHaveAttribute('href', '/branch/members/42');
    expect(searched).toEqual(['98765']);
    const all = screen.getByRole('link', { name: 'See all 7 results' });
    expect(all).toHaveAttribute('href', '/branch/members?search=98765');
    expect(within(result).getByText('Rahul Sharma')).toBeInTheDocument();
  });

  it('says so when nothing matches', async () => {
    useServer((c) => {
      if (c.url === '/manage/dashboard') return { data: { activeMembers: 40, activityTrend: [], branches: [] } };
      if (c.url === '/manage/renewals-due') return { data: page([]) };
      if (c.url === '/manage/members') return { data: page([]) };
    }, []);
    renderStaff('BRANCH_ADMIN', '/branch');
    fireEvent.change(await screen.findByRole('textbox', { name: 'Find a member' }, { timeout: 15_000 }), { target: { value: 'zz' } });
    expect(await screen.findByText('No member matches "zz"', {}, { timeout: 5_000 })).toBeInTheDocument();
  });
});
