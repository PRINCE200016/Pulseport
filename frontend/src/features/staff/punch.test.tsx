import { describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { page, renderStaff, useServer } from '../../test/staffServer';

vi.setConfig({ testTimeout: 60_000 });

const summary = { date: '2026-10-24', activeMembers: 40, cameToday: 12, insideNow: 3, notYetToday: 28, notComing7Days: 5 };
const minutesAgo = (m: number) => new Date(Date.now() - m * 60_000).toISOString();

describe('attendance KPIs and lists (M7.13)', () => {
  it('shows the four attendance tiles on the dashboard, linked to the attendance tabs', async () => {
    useServer((c) => {
      if (c.url === '/manage/dashboard') return { data: { activeMembers: 40, activityTrend: [], branches: [] } };
      if (c.url === '/manage/renewals-due') return { data: page([]) };
      if (c.url === '/manage/attendance/summary') return { data: summary };
    }, []);
    renderStaff('BRANCH_ADMIN', '/branch');
    const row = await screen.findByRole('region', { name: 'Attendance today' }, { timeout: 15_000 });
    expect(await within(row).findByRole('link', { name: /12\s*Came today/ })).toHaveAttribute('href', '/branch/attendance');
    expect(within(row).getByRole('link', { name: /3\s*Inside now/ })).toHaveAttribute('href', '/branch/attendance?tab=inside');
    expect(within(row).getByRole('link', { name: /28\s*Not yet today/ })).toHaveClass('pp-stat-card--attention');
    expect(within(row).getByRole('link', { name: /5\s*Not coming 7\+ days/ })).toHaveAttribute('href', '/branch/attendance?tab=not-coming');
  });

  it('hides the tiles when attendance is not available', async () => {
    useServer((c) => {
      if (c.url === '/manage/dashboard') return { data: { activeMembers: 40, activityTrend: [], branches: [] } };
      if (c.url === '/manage/renewals-due') return { data: page([]) };
      if (c.url === '/manage/attendance/summary') return { status: 403, data: { success: false, errorCode: 'FEATURE_NOT_IN_PLAN' } };
    }, []);
    renderStaff('BRANCH_ADMIN', '/branch');
    expect(await screen.findByText('Active members', {}, { timeout: 15_000 })).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole('region', { name: 'Attendance today' })).not.toBeInTheDocument());
  });

  it('lists who is inside with the time spent and checks a member out', async () => {
    const patched: string[] = [];
    let rows = [
      { id: 7, memberId: 42, memberName: 'Rahul Sharma', memberCode: 'GYM0001-M0042', memberPhone: '9876543210', checkInAt: minutesAgo(35), method: 'APP' },
      { id: 8, memberId: 43, memberName: 'Isha Joshi', memberCode: 'GYM0001-M0043', memberPhone: null, checkInAt: minutesAgo(70), method: 'STAFF' },
    ];
    useServer((c) => {
      if (c.url === '/manage/attendance/inside') return { data: rows };
      if (c.url === '/manage/attendance/7/check-out') {
        patched.push(c.method ?? '');
        rows = rows.filter((r) => r.id !== 7);
        return { data: { id: 7 } };
      }
    }, []);
    renderStaff('BRANCH_ADMIN', '/branch/attendance?tab=inside');
    const rahul = await screen.findByRole('listitem', { name: 'Rahul Sharma' });
    expect(within(rahul).getByText(/35\s?m/)).toBeInTheDocument();
    expect(within(rahul).getByText(/Punched in by app/)).toBeInTheDocument();
    expect(within(rahul).getByRole('link', { name: /Call Rahul Sharma/ })).toHaveAttribute('href', 'tel:9876543210');
    expect(within(screen.getByRole('listitem', { name: 'Isha Joshi' })).getByText(/1\s?h 10\s?m/)).toBeInTheDocument();

    fireEvent.click(within(rahul).getByRole('button', { name: /Check out Rahul Sharma/ }));
    await waitFor(() => expect(patched).toEqual(['patch']));
    await waitFor(() => expect(screen.queryByRole('listitem', { name: 'Rahul Sharma' })).not.toBeInTheDocument());
  });

  it('lists members not coming for 7+ days with call and WhatsApp', async () => {
    useServer((c) => {
      if (c.url === '/manage/attendance/not-coming')
        return {
          data: [
            { memberId: 42, memberCode: 'GYM0001-M0042', fullName: 'Rahul Sharma', phone: '9876543210', branchName: 'Kothrud', lastVisit: '2026-10-10', daysSince: 14 },
            { memberId: 44, memberCode: 'GYM0001-M0044', fullName: 'Neha Patil', phone: '9876500000', branchName: 'Kothrud', lastVisit: null, daysSince: null },
          ],
        };
    }, []);
    renderStaff('BRANCH_ADMIN', '/branch/attendance?tab=not-coming');
    const rahul = await screen.findByRole('listitem', { name: 'Rahul Sharma' });
    expect(within(rahul).getByText('14 days away')).toBeInTheDocument();
    expect(within(rahul).getByRole('link', { name: /WhatsApp Rahul Sharma/ })).toHaveAttribute('href', expect.stringContaining('https://wa.me/919876543210'));
    expect(within(screen.getByRole('listitem', { name: 'Neha Patil' })).getByText('Never came')).toBeInTheDocument();
  });

  it('nudges on WhatsApp with the gym message in the member language and records it (#8, D77)', async () => {
    const sends: unknown[] = [];
    useServer((c) => {
      if (c.url === '/manage/attendance/not-coming')
        return { data: [{ memberId: 42, memberCode: 'GYM0001-M0042', fullName: 'Rahul Sharma', phone: '9876543210', lastVisit: '2026-10-10', daysSince: 14, uiLanguage: 'hi' }] };
      if (c.url === '/manage/whatsapp/lists/NOT_COMING') {
        expect(c.params).toMatchObject({ days: 7 });
        return {
          data: page([{ kind: 'NOT_COMING', targetId: 42, name: 'Rahul Sharma', phone: '9876543210', language: 'HINDI', message: 'राहुल, हम आपको याद कर रहे हैं!', refKey: 'd2026-10-28' }]),
        };
      }
      if (c.url === '/manage/whatsapp/sends') {
        sends.push(JSON.parse(c.data as string));
        return { data: { sentAt: new Date().toISOString(), sentByName: 'Neha' } };
      }
    }, ['WHATSAPP_TOOLS']);
    renderStaff('BRANCH_ADMIN', '/branch/attendance?tab=not-coming');
    const rahul = await screen.findByRole('listitem', { name: 'Rahul Sharma' }, { timeout: 15_000 });
    const nudge = await within(rahul).findByRole('link', { name: 'Send a WhatsApp message to Rahul Sharma' }, { timeout: 15_000 });
    expect(nudge).toHaveAttribute('href', expect.stringContaining(encodeURIComponent('हम आपको याद कर रहे हैं')));
    fireEvent.click(nudge);
    await waitFor(() => expect(sends).toEqual([{ kind: 'NOT_COMING', targetId: 42, refKey: 'd2026-10-28' }]));
    expect(await within(rahul).findByText('Sent')).toBeInTheDocument();
  });
});
