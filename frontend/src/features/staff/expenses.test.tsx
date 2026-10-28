import { describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { body, renderStaff, useServer } from '../../test/staffServer';
import { isoToday } from '../../utils/format';

vi.setConfig({ testTimeout: 60_000 });

const today = isoToday();
const rent = { id: 4, date: today, branchId: 11, branchName: 'Kothrud', category: 'RENT', amount: 25000, note: 'October rent' };
const light = { id: 5, date: today, branchId: null, branchName: null, category: 'ELECTRICITY', amount: 3200, note: null };
const page = (items: unknown[]) => ({ items, page: 0, size: 20, totalItems: items.length, totalPages: 1 });
const branches = page([
  { id: 11, name: 'Kothrud', status: 'ACTIVE' },
  { id: 12, name: 'Baner', status: 'ACTIVE' },
]);
const money = { month: today.slice(0, 7), total: 45000, expenses: 28200, profit: 16800, gymWideExpenses: 3200, expenseCategories: [{ category: 'RENT', amount: 25000 }] };

describe('owner expenses (#17, D83)', () => {
  it('lists the month with its total and filters by category', async () => {
    const asked: Record<string, unknown>[] = [];
    useServer((config) => {
      if (config.url === '/owner/expenses') {
        asked.push(config.params);
        return { data: page(config.params?.category === 'RENT' ? [rent] : [rent, light]) };
      }
      if (config.url === '/owner/branches') return { data: branches };
      if (config.url === '/owner/money') return { data: money };
    }, ['MONEY_DASHBOARD']);
    renderStaff('GYM_OWNER', '/owner/expenses');
    expect((await screen.findAllByText('October rent', {}, { timeout: 15_000 })).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/Whole gym/).length).toBeGreaterThan(0);
    expect(screen.getByText(/: ₹28,200$/)).toBeInTheDocument();

    fireEvent.click(within(screen.getByRole('group', { name: 'Category' })).getByRole('button', { name: 'Rent' }));
    await waitFor(() => expect(asked.at(-1)).toMatchObject({ category: 'RENT' }));
    expect(await screen.findByText(/: ₹25,000$/)).toBeInTheDocument();
  });

  it('adds a whole-gym expense', async () => {
    const saved: Record<string, unknown>[] = [];
    useServer((config) => {
      if (config.url === '/owner/expenses' && config.method === 'post') {
        saved.push(body(config));
        return { data: { ...light, id: 9 } };
      }
      if (config.url === '/owner/expenses') return { data: page([]) };
      if (config.url === '/owner/branches') return { data: branches };
      if (config.url === '/owner/money') return { data: money };
    }, ['MONEY_DASHBOARD']);
    renderStaff('GYM_OWNER', '/owner/expenses/new');
    const sheet = await screen.findByRole('dialog', {}, { timeout: 15_000 });
    fireEvent.change(within(sheet).getByLabelText('Amount'), { target: { value: '3200' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Add expense' }));
    expect(await within(sheet).findByText('Choose a category')).toBeInTheDocument();
    expect(saved).toHaveLength(0);

    fireEvent.click(within(sheet).getByRole('radio', { name: 'Electricity' }));
    fireEvent.change(within(sheet).getByLabelText(/^Note/), { target: { value: ' Meter bill ' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Add expense' }));
    await waitFor(() => expect(saved).toHaveLength(1));
    expect(saved[0]).toEqual({ date: today, category: 'ELECTRICITY', amount: 3200, note: 'Meter bill' });
  });

  it('edits and deletes an expense from the list', async () => {
    const calls: { method?: string; url?: string; body?: unknown }[] = [];
    useServer((config) => {
      if (config.url === '/owner/expenses/4') {
        calls.push({ method: config.method, url: config.url, body: config.data ? body(config) : undefined });
        return { data: config.method === 'delete' ? null : rent };
      }
      if (config.url === '/owner/expenses') return { data: page([rent]) };
      if (config.url === '/owner/branches') return { data: branches };
      if (config.url === '/owner/money') return { data: money };
    }, ['MONEY_DASHBOARD']);
    renderStaff('GYM_OWNER', '/owner/expenses');
    fireEvent.click((await screen.findAllByText('October rent', {}, { timeout: 15_000 }))[0]);
    let sheet = await screen.findByRole('dialog');
    expect(within(sheet).getByRole('radio', { name: 'Rent' })).toHaveAttribute('aria-checked', 'true');
    fireEvent.change(within(sheet).getByLabelText('Amount'), { target: { value: '26000' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Save expense' }));
    await waitFor(() => expect(calls).toHaveLength(1));
    expect(calls[0]).toMatchObject({ method: 'put', body: { date: today, branchId: 11, category: 'RENT', amount: 26000, note: 'October rent' } });

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    fireEvent.click(screen.getAllByText('October rent')[0]);
    sheet = await screen.findByRole('dialog');
    fireEvent.click(within(sheet).getByRole('button', { name: /Delete expense/ }));
    fireEvent.click(await screen.findByRole('button', { name: 'Delete expense' }));
    await waitFor(() => expect(calls.some((c) => c.method === 'delete')).toBe(true));
  });
});
