import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { App as AntdApp } from 'antd';
import { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { MotionGlobalConfig } from 'motion/react';
import '../../i18n/i18n';
import { apiClient } from '../../api/axios';
import { MotionProvider } from '../../components/motion/motion';
import { signIn } from '../../test/render';
import { isoToday } from '../../utils/format';
import { staffRoutes } from './routes';
import { daysLeftTone } from './components';
import { paidDaysLeft } from './api';

type Reply = { status?: number; data?: unknown };
type Handler = (config: InternalAxiosRequestConfig) => Reply | undefined;

/** Fake backend: each handler answers or passes; unknown calls fail with 404. */
const useServer = (handler: Handler) => {
  const adapter = vi.fn(async (config: InternalAxiosRequestConfig) => {
    const reply = handler(config) ?? { status: 404, data: { success: false, errorCode: 'NOT_FOUND', message: `No mock for ${config.url}` } };
    const status = reply.status ?? 200;
    const body = status >= 400 ? reply.data : { success: true, data: reply.data };
    const response = { status, data: body, headers: {}, config, statusText: '' };
    if (status >= 400) throw new AxiosError('failed', String(status), config, null, response);
    return response;
  });
  apiClient.defaults.adapter = adapter;
  return adapter;
};

const page = <T,>(items: T[]) => ({ items, page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 });

const renderStaff = (role: 'GYM_OWNER' | 'BRANCH_ADMIN', path: string) => {
  signIn(role, { branchId: role === 'BRANCH_ADMIN' ? 11 : null, fullName: 'Priya Nair' });
  const base = role === 'GYM_OWNER' ? '/owner' : '/branch';
  const router = createMemoryRouter([{ path: base, children: staffRoutes(role) }], { initialEntries: [path] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const result = render(
    <QueryClientProvider client={client}>
      <AntdApp>
        <MotionProvider>
          <RouterProvider router={router} />
        </MotionProvider>
      </AntdApp>
    </QueryClientProvider>,
  );
  return Object.assign(result, { router });
};

const LONG = { timeout: 5000 };

beforeAll(() => {
  MotionGlobalConfig.skipAnimations = true;
  // jsdom has no ResizeObserver; Recharts' ResponsiveContainer needs one
  globalThis.ResizeObserver ??= class {
    observe() {}
    unobserve() {}
    disconnect() {}
  } as unknown as typeof ResizeObserver;
});
afterEach(() => vi.restoreAllMocks());

describe('approvals', () => {
  it('notes a phone that other members already use, without blocking approval (#7, D68)', async () => {
    useServer((config) => {
      if (config.url === '/manage/approvals') {
        return {
          data: page([
            {
              id: 119, fullName: 'Sunita Sharma', phone: '9876543210', email: 'sunita@example.com', branchId: 11, branchName: 'Koramangala',
              registeredAt: new Date().toISOString(),
              phoneMatch: { members: [{ id: 42, memberCode: 'GYM0007-M0042', fullName: 'Rahul Sharma', branchId: 11, status: 'ACTIVE' }], inOtherBranch: false },
            },
            { id: 120, fullName: 'Amit Verma', phone: '9876500000', email: 'amit@example.com', branchId: 11, registeredAt: new Date().toISOString(), phoneMatch: null },
          ]),
        };
      }
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/approvals');

    const card = await screen.findByRole('article', { name: 'Sunita Sharma' }, LONG);
    const note = within(card).getByRole('note');
    expect(note).toHaveTextContent('Phone also used by Rahul Sharma (GYM0007-M0042)');
    expect(within(note).getByRole('link', { name: 'Rahul Sharma' })).toHaveAttribute('href', '/branch/members/42');
    expect(within(card).getByRole('button', { name: 'Approve member' })).toBeEnabled();
    expect(within(screen.getByRole('article', { name: 'Amit Verma' })).queryByRole('note')).not.toBeInTheDocument();
  });

  it('warns on edit when the new phone belongs to another member and saves anyway (#7, D68)', async () => {
    const bodies: Record<string, unknown>[] = [];
    useServer((config) => {
      if (config.url === '/manage/members/43' && config.method === 'get') {
        return { data: { id: 43, fullName: 'Priya Sharma', phone: '9000000009', email: 'priya@example.com', branchId: 11, status: 'ACTIVE' } };
      }
      if (config.url === '/manage/members/43' && config.method === 'put') {
        const sent = JSON.parse(config.data as string) as Record<string, unknown>;
        bodies.push(sent);
        if (!sent.confirmDuplicatePhone) {
          return {
            status: 409,
            data: {
              success: false, errorCode: 'PHONE_IN_USE', message: 'This phone number already belongs to a member of this gym. Add anyway?',
              fieldErrors: [{ field: 'phone', message: 'Already used by another member of this gym' }],
              data: { members: [], inOtherBranch: true },
            },
          };
        }
        return { data: { id: 43, fullName: 'Priya Sharma', phone: '9876543210' } };
      }
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/members/43/edit');
    const sheet = await screen.findByRole('dialog', {}, LONG);
    fireEvent.change(await within(sheet).findByLabelText('Phone', {}, LONG), { target: { value: '9876543210' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Save member' }));

    const notice = await within(sheet).findByRole('alert', {}, LONG);
    expect(within(notice).getByText('Also used in another branch of this gym')).toBeInTheDocument();
    fireEvent.click(await within(notice).findByRole('button', { name: 'Save anyway' }));
    await waitFor(() => expect(bodies).toHaveLength(2));
    expect(bodies[1]).toMatchObject({ phone: '9876543210', confirmDuplicatePhone: true });
  });

  it('approves with the chosen plan, start date and the plan price as amount, then the card leaves (#3)', async () => {
    let approved = false;
    let body: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/manage/approvals')
        return {
          data: page(
            approved
              ? []
              : [{ id: 118, fullName: 'Rahul Sharma', phone: '9876543210', email: 'rahul@example.com', branchId: 11, branchName: 'Koramangala', registeredAt: new Date().toISOString() }],
          ),
        };
      if (config.url === '/manage/membership-plans')
        return { data: page([{ id: 31, name: 'Monthly', durationDays: 30, price: 1500, active: true }]) };
      if (config.url === '/manage/approvals/118/approve' && config.method === 'patch') {
        approved = true;
        body = JSON.parse(config.data as string);
        return { data: { memberId: 118, fullName: 'Rahul Sharma', memberCode: 'GYM0007-M0042', status: 'ACTIVE' } };
      }
      return undefined;
    });
    const { router } = renderStaff('BRANCH_ADMIN', '/branch/approvals');

    const card = await screen.findByRole('article', { name: 'Rahul Sharma' }, LONG);
    expect(within(card).getByRole('link', { name: '9876543210' })).toHaveAttribute('href', 'tel:9876543210');
    fireEvent.click(within(card).getByRole('button', { name: 'Approve member' }));

    const sheet = await screen.findByRole('dialog', {}, LONG);
    fireEvent.mouseDown(await within(sheet).findByRole('combobox', { name: 'Membership plan' }, LONG));
    fireEvent.click(await screen.findByText(/Monthly · 30/, {}, LONG));
    fireEvent.click(within(sheet).getByRole('button', { name: 'Approve member' }));

    await waitFor(() => expect(body).toEqual({ planId: 31, startDate: isoToday(), amount: 1500, paymentMode: 'CASH' }), LONG);
    await waitFor(() => expect(screen.queryByRole('article', { name: 'Rahul Sharma' })).not.toBeInTheDocument(), LONG);
    // The chosen plan made the form dirty; after approving the sheet still closes without asking
    await waitFor(() => expect(router.state.location.pathname).toBe('/branch/approvals'), LONG);
    expect(screen.queryAllByText('Leave without saving?')).toHaveLength(0);
  });

  it('with no membership plan the owner is sent to create one, and approving is not possible (#3)', async () => {
    useServer((config) => {
      if (config.url === '/manage/approvals')
        return { data: page([{ id: 118, fullName: 'Rahul Sharma', phone: '9876543210', email: 'rahul@example.com', branchId: 11, branchName: 'Koramangala', registeredAt: new Date().toISOString() }]) };
      if (config.url === '/manage/membership-plans') return { data: page([]) };
      if (config.url === '/owner/branches') return { data: page([{ id: 11, name: 'Koramangala', status: 'ACTIVE' }]) };
      return undefined;
    });
    renderStaff('GYM_OWNER', '/owner/approvals/118/approve');
    const sheet = await screen.findByRole('dialog', {}, LONG);
    expect(await within(sheet).findByText('No membership plan yet', {}, LONG)).toBeInTheDocument();
    expect(within(sheet).getByRole('link', { name: 'Create a plan' })).toHaveAttribute('href', '/owner/plans/new');
    expect(within(sheet).getByRole('button', { name: 'Approve member' })).toBeDisabled();
  });
});

describe('branch scope', () => {
  const members = () =>
    useServer((config) => {
      if (config.url === '/manage/members') return { data: page([{ id: 1, fullName: 'Rahul Sharma', memberCode: 'GYM0007-M0042', phone: '9876543210', status: 'ACTIVE', membershipState: 'ACTIVE', daysLeft: 12, branchName: 'Koramangala' }]) };
      if (config.url === '/owner/branches') return { data: page([{ id: 11, name: 'Koramangala', status: 'ACTIVE' }]) };
      return undefined;
    });

  it('shows the branch selector to the owner', async () => {
    members();
    renderStaff('GYM_OWNER', '/owner/members');
    expect(await screen.findByText('Rahul Sharma', {}, LONG)).toBeInTheDocument();
    expect(screen.getByLabelText('Branch')).toBeInTheDocument();
    expect(screen.getByText(/Koramangala/)).toBeInTheDocument();
  });

  it('never shows a branch selector or branch name to a branch admin', async () => {
    const adapter = members();
    renderStaff('BRANCH_ADMIN', '/branch/members');
    expect(await screen.findByText('Rahul Sharma', {}, LONG)).toBeInTheDocument();
    expect(screen.queryByLabelText('Branch')).not.toBeInTheDocument();
    expect(screen.queryByText(/Koramangala/)).not.toBeInTheDocument();
    expect(adapter.mock.calls.some(([c]) => c.url === '/owner/branches')).toBe(false);
  });
});

describe('member activity', () => {
  it('shows sleep only as an average with the privacy caption', async () => {
    useServer((config) => {
      if (config.url === '/manage/members/118')
        return { data: { id: 118, fullName: 'Rahul Sharma', memberCode: 'GYM0007-M0042', status: 'ACTIVE', profile: { healthDataConsent: true } } };
      if (config.url === '/manage/members/118/health')
        return {
          data: {
            memberId: 118,
            days: [{ date: isoToday(), logged: true, steps: 8000, sleepMinutes: 999 }],
            averages: { loggedDays: 1, steps: 8000, sleepMinutes: 390, waterGlasses: 6, caloriesBurned: 450, workoutMinutes: 32 },
            recentWorkouts: [],
            weights: [],
          },
        };
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/members/118?tab=activity');

    expect(await screen.findByText('Detailed sleep times are private to the member.', {}, LONG)).toBeInTheDocument();
    expect(screen.getByText('6 h 30 m')).toBeInTheDocument();
    expect(screen.queryByText(/16 h 39 m|999/)).not.toBeInTheDocument();
  });
});

describe('bulk import', () => {
  it('shows the counts and the rejected-rows download', async () => {
    let uploaded: unknown = null;
    useServer((config) => {
      if (config.url === '/manage/members/import/check') {
        return { data: { branchId: 11, totalRows: 8, importable: 2, rejected: 6, memberSlotsLeft: null, errors: [], phoneWarnings: [] } };
      }
      if (config.url === '/manage/members/import' && config.method === 'post') {
        uploaded = config.data;
        return {
          data: {
            imported: 2,
            rejected: 6,
            errorFileId: 'abc123',
            errors: [{ row: 4, email: 'bad.phone@example.com', reason: 'Phone must be a 10-digit Indian mobile number' }],
          },
        };
      }
      return undefined;
    });
    const { container } = renderStaff('BRANCH_ADMIN', '/branch/import');
    await screen.findByText('Upload file', {}, LONG);

    const input = container.querySelector('input[type="file"]') as HTMLInputElement;
    fireEvent.change(input, { target: { files: [new File(['x'], 'members.xlsx')] } });
    fireEvent.click(await screen.findByRole('button', { name: 'Check file' }));
    expect(await screen.findByText('2 of 8 rows can be imported', {}, LONG)).toBeInTheDocument();
    fireEvent.click(await screen.findByRole('button', { name: 'Import members' }));

    expect(await screen.findByText('2 imported, 6 rejected', {}, LONG)).toBeInTheDocument();
    expect(uploaded).toBeInstanceOf(FormData);
    expect(screen.getByText('Phone must be a 10-digit Indian mobile number')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Download rejected rows/ })).toBeInTheDocument();
  });

  it('checks the file first and imports shared phones only when ticked (#7, D68)', async () => {
    const imports: unknown[] = [];
    useServer((config) => {
      if (config.url === '/manage/members/import/check') {
        return {
          data: {
            branchId: 11, totalRows: 3, importable: 1, rejected: 0, memberSlotsLeft: null, errors: [],
            phoneWarnings: [
              { row: 3, email: 'kid@example.com', phone: '9000000001', sameAsRow: 2, match: null },
              { row: 4, email: 'wife@example.com', phone: '9000000002', sameAsRow: null, match: { members: [{ id: 42, memberCode: 'GYM0007-M0042', fullName: 'Rahul Sharma' }], inOtherBranch: false } },
            ],
          },
        };
      }
      if (config.url === '/manage/members/import' && config.method === 'post') {
        imports.push(config.params);
        return { data: { imported: 3, rejected: 0, errors: [] } };
      }
      return undefined;
    });
    const { container } = renderStaff('BRANCH_ADMIN', '/branch/import');
    await screen.findByText('Upload file', {}, LONG);
    fireEvent.change(container.querySelector('input[type="file"]')!, { target: { files: [new File(['x'], 'members.xlsx')] } });
    fireEvent.click(await screen.findByRole('button', { name: 'Check file' }));

    expect(await screen.findByText('2 rows have a phone number other members already use:', {}, LONG)).toBeInTheDocument();
    expect(screen.getByText('Same phone as row 2')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Rahul Sharma' })).toHaveAttribute('href', '/branch/members/42');
    fireEvent.click(screen.getByRole('checkbox', { name: /Import these too/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Import members' }));
    await waitFor(() => expect(imports).toEqual([{ allowDuplicatePhones: true }]));
  });

  it('marks the bad cell of each rejected row with its reason and offers the rows to fix (#14, D82)', async () => {
    useServer((config) => {
      if (config.url === '/manage/members/import/check') {
        return {
          data: {
            branchId: 11, totalRows: 3, importable: 1, rejected: 2, memberSlotsLeft: null, phoneWarnings: [], errorFileId: 'fix123',
            columns: [{ key: 'fullName', label: 'Full name' }, { key: 'phone', label: 'Phone' }, { key: 'email', label: 'Email' }],
            errors: [
              {
                row: 3, email: 'ravi@example.com', reason: 'Phone must be a 10-digit Indian mobile number',
                values: { fullName: 'Ravi Kumar', phone: '98765', email: 'ravi@example.com' },
                fieldErrors: [{ field: 'phone', message: 'Phone must be a 10-digit Indian mobile number' }],
              },
              { row: 4, email: 'sita@example.com', reason: 'Repeated in the file (row 2)', values: { fullName: 'Sita', phone: '9876543210', email: 'sita@example.com' }, fieldErrors: [] },
            ],
          },
        };
      }
      return undefined;
    });
    const { container } = renderStaff('BRANCH_ADMIN', '/branch/import');
    await screen.findByText('Upload file', {}, LONG);
    fireEvent.change(container.querySelector('input[type="file"]')!, { target: { files: [new File(['x'], 'members.xlsx')] } });
    fireEvent.click(await screen.findByRole('button', { name: 'Check file' }));

    const rows = await screen.findByRole('list', { name: /rejected/i }, LONG);
    const ravi = within(rows).getByText('Row 3').closest('li')!;
    const phone = within(ravi).getByText('98765').closest('.pp-import-cell')!;
    expect(phone).toHaveClass('pp-import-cell--bad');
    expect(within(phone as HTMLElement).getByText('Phone must be a 10-digit Indian mobile number')).toBeInTheDocument();
    expect(within(ravi).getByText('Ravi Kumar').closest('.pp-import-cell')).not.toHaveClass('pp-import-cell--bad');
    // A problem with the whole row shows the row's reason
    expect(within(rows).getByText(/Repeated in the file \(row 2\)/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Download rows to fix/ })).toBeInTheDocument();
    expect(screen.getByText(/choose the file again and check it again/)).toBeInTheDocument();
  });

  it('rejects a file that is not .xlsx before uploading', async () => {
    useServer(() => undefined);
    const { container } = renderStaff('BRANCH_ADMIN', '/branch/import');
    await screen.findByText('Upload file', {}, LONG);
    fireEvent.change(container.querySelector('input[type="file"]')!, { target: { files: [new File(['x'], 'members.csv')] } });
    expect(await screen.findByText('Choose an Excel file (.xlsx).')).toBeInTheDocument();
  });
});

describe('renewals', () => {
  it('counts days left to paid-until, including a renewal queued after the current membership', () => {
    expect(paidDaysLeft(0, '2026-10-11', '2027-04-09')).toBe(180);
    expect(paidDaysLeft(5, '2026-10-16', '2026-10-16')).toBe(5);
    expect(paidDaysLeft(2, '2026-10-13', undefined)).toBe(2);
  });

  it('maps days left to tag tones: 0-1 danger, 2-3 warning, 4+ neutral', () => {
    expect([0, 1, 2, 3, 4, 7].map(daysLeftTone)).toEqual(['danger', 'danger', 'warning', 'warning', 'neutral', 'neutral']);
  });

  it('renders each row with its days-left tag and a call link', async () => {
    useServer((config) =>
      config.url === '/manage/renewals-due'
        ? {
            data: page([
              { memberId: 1, membershipId: 1, fullName: 'Asha Rao', phone: '9000000001', daysLeft: 0, endDate: isoToday() },
              { memberId: 2, membershipId: 2, fullName: 'Vikram Singh', phone: '9000000002', daysLeft: 3, endDate: isoToday() },
              { memberId: 3, membershipId: 3, fullName: 'Neha Joshi', phone: '9000000003', daysLeft: 6, endDate: isoToday() },
            ]),
          }
        : undefined,
    );
    renderStaff('BRANCH_ADMIN', '/branch/renewals');

    const tag = async (name: string) => within(await screen.findByRole('article', { name }, LONG)).getByText(/Ends today|left/);
    expect(await tag('Asha Rao')).toHaveClass('pp-status-tag--danger');
    expect(await tag('Vikram Singh')).toHaveClass('pp-status-tag--warning');
    expect(await tag('Neha Joshi')).toHaveClass('pp-staff-tag--neutral');
    expect(screen.getByRole('link', { name: '9000000002' })).toHaveAttribute('href', 'tel:9000000002');
  });
});

describe('add member (add-on)', () => {
  const plans = page([{ id: 31, name: 'Monthly', durationDays: 30, price: 1500, active: true }]);
  const choosePlan = async (sheet: HTMLElement) => {
    fireEvent.mouseDown(await within(sheet).findByRole('combobox', { name: 'Membership plan' }, LONG));
    fireEvent.click(await screen.findByText(/Monthly · 30/, {}, LONG));
  };
  const fill = (sheet: HTMLElement) => {
    fireEvent.change(within(sheet).getByLabelText('Full name'), { target: { value: 'Ravi Kumar' } });
    fireEvent.change(within(sheet).getByLabelText('Phone'), { target: { value: '9876543210' } });
    fireEvent.change(within(sheet).getByLabelText('Email'), { target: { value: 'ravi@example.com' } });
  };

  it('owners choose a branch; the branch is required', async () => {
    useServer((config) => {
      if (config.url === '/manage/members' && config.method === 'get') return { data: page([]) };
      if (config.url === '/owner/branches') return { data: page([{ id: 11, name: 'Koramangala', status: 'ACTIVE' }]) };
      if (config.url === '/manage/membership-plans') return { data: plans };
      return undefined;
    });
    renderStaff('GYM_OWNER', '/owner/members/new');
    const sheet = await screen.findByRole('dialog', {}, LONG);
    expect(within(sheet).getByLabelText('Branch')).toBeInTheDocument();
    fireEvent.click(within(sheet).getByRole('button', { name: 'Add member' }));
    expect(await within(sheet).findByText('Choose a branch.')).toBeInTheDocument();
  });

  it('branch admins have no branch select; server field errors land on the fields', async () => {
    let body: Record<string, unknown> | null = null;
    useServer((config) => {
      if (config.url === '/manage/members' && config.method === 'get') return { data: page([]) };
      if (config.url === '/manage/membership-plans') return { data: plans };
      if (config.url === '/manage/members' && config.method === 'post') {
        body = JSON.parse(config.data as string);
        return {
          status: 409,
          data: { success: false, errorCode: 'DUPLICATE', message: 'Exists', fieldErrors: [{ field: 'email', message: 'Email is already registered' }] },
        };
      }
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/members/new');
    const sheet = await screen.findByRole('dialog', {}, LONG);
    expect(within(sheet).queryByLabelText('Branch')).not.toBeInTheDocument();
    fill(sheet);
    await choosePlan(sheet);
    fireEvent.click(within(sheet).getByRole('button', { name: 'Add member' }));

    expect(await within(sheet).findByText('Email is already registered', {}, LONG)).toBeInTheDocument();
    expect(body).toMatchObject({
      fullName: 'Ravi Kumar',
      phone: '9876543210',
      email: 'ravi@example.com',
      membership: { planId: 31, startDate: isoToday(), amount: 1500 },
    });
    expect(body).not.toHaveProperty('branchId');
  });

  it('opens the new member after saving, without the unsaved-changes prompt', async () => {
    useServer((config) => {
      if (config.url === '/manage/members' && config.method === 'get') return { data: page([]) };
      if (config.url === '/manage/membership-plans') return { data: plans };
      if (config.url === '/manage/members' && config.method === 'post') return { status: 201, data: { id: 55, fullName: 'Ravi Kumar', memberCode: 'GYM0007-M0055' } };
      return undefined;
    });
    const { router } = renderStaff('BRANCH_ADMIN', '/branch/members/new');
    const sheet = await screen.findByRole('dialog', {}, LONG);
    fill(sheet);
    await choosePlan(sheet);
    fireEvent.click(within(sheet).getByRole('button', { name: 'Add member' }));

    await waitFor(() => expect(router.state.location.pathname).toBe('/branch/members/55'), LONG);
    expect(screen.queryAllByText('Leave without saving?')).toHaveLength(0);
  });

  it('warns when the phone belongs to another member and saves anyway on confirm (#7, D68)', async () => {
    const bodies: Record<string, unknown>[] = [];
    useServer((config) => {
      if (config.url === '/manage/members' && config.method === 'get') return { data: page([]) };
      if (config.url === '/manage/membership-plans') return { data: plans };
      if (config.url === '/manage/members' && config.method === 'post') {
        const sent = JSON.parse(config.data as string) as Record<string, unknown>;
        bodies.push(sent);
        if (!sent.confirmDuplicatePhone) {
          return {
            status: 409,
            data: {
              success: false,
              errorCode: 'PHONE_IN_USE',
              message: 'This phone number already belongs to a member of this gym. Add anyway?',
              fieldErrors: [{ field: 'phone', message: 'Already used by another member of this gym' }],
              data: { members: [{ id: 42, memberCode: 'GYM0007-M0042', fullName: 'Rahul Sharma', branchId: 11, status: 'ACTIVE' }], inOtherBranch: true },
            },
          };
        }
        return { status: 201, data: { id: 56, fullName: 'Ravi Kumar', memberCode: 'GYM0007-M0056' } };
      }
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/members/new');
    const sheet = await screen.findByRole('dialog', {}, LONG);
    fill(sheet);
    await choosePlan(sheet);
    fireEvent.click(within(sheet).getByRole('button', { name: 'Add member' }));

    const notice = await within(sheet).findByRole('alert', {}, LONG);
    expect(within(notice).getByText('This phone number is already in use')).toBeInTheDocument();
    expect(within(notice).getByRole('link', { name: 'Rahul Sharma' })).toHaveAttribute('href', '/branch/members/42');
    expect(within(notice).getByText('(GYM0007-M0042)')).toBeInTheDocument();
    expect(within(notice).getByText('Also used in another branch of this gym')).toBeInTheDocument();
    fireEvent.click(await within(notice).findByRole('button', { name: 'Save anyway' }));

    await waitFor(() => expect(bodies).toHaveLength(2));
    expect(bodies[0]).not.toHaveProperty('confirmDuplicatePhone');
    expect(bodies[1]).toMatchObject({ phone: '9876543210', confirmDuplicatePhone: true });
  });

  it('requires a plan, and maps the server membership errors onto the fields (#3, D65)', async () => {
    let posted = 0;
    useServer((config) => {
      if (config.url === '/manage/members' && config.method === 'get') return { data: page([]) };
      if (config.url === '/manage/membership-plans') return { data: plans };
      if (config.url === '/manage/members' && config.method === 'post') {
        posted += 1;
        return {
          status: 400,
          data: { success: false, errorCode: 'VALIDATION_ERROR', message: 'Invalid', fieldErrors: [{ field: 'membership.startDate', message: 'Start date is too far back' }] },
        };
      }
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/members/new');
    const sheet = await screen.findByRole('dialog', {}, LONG);
    fill(sheet);
    fireEvent.click(within(sheet).getByRole('button', { name: 'Add member' }));
    expect(await within(sheet).findByText('Choose a membership plan.', {}, LONG)).toBeInTheDocument();
    expect(posted).toBe(0);

    await choosePlan(sheet);
    fireEvent.click(within(sheet).getByRole('button', { name: 'Add member' }));
    expect(await within(sheet).findByText('Start date is too far back', {}, LONG)).toBeInTheDocument();
  });

  it('explains what to do when the branch has no plan yet, and cannot save', async () => {
    useServer((config) => {
      if (config.url === '/manage/members' && config.method === 'get') return { data: page([]) };
      if (config.url === '/manage/membership-plans') return { data: page([]) };
      return undefined;
    });
    renderStaff('BRANCH_ADMIN', '/branch/members/new');
    const sheet = await screen.findByRole('dialog', {}, LONG);
    expect(await within(sheet).findByText('No membership plan yet', {}, LONG)).toBeInTheDocument();
    expect(within(sheet).getByText(/Ask the gym owner to create one/)).toBeInTheDocument();
    expect(within(sheet).getByRole('button', { name: 'Add member' })).toBeDisabled();
  });
});
