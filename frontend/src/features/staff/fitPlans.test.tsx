import { describe, expect, it, vi } from 'vitest';
import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { body, renderStaff, useServer } from '../../test/staffServer';

vi.setConfig({ testTimeout: 60_000 });

const beginner = {
  id: 1,
  kind: 'WORKOUT',
  name: 'Beginner split',
  active: true,
  workout: { days: [{ name: 'Push', exercises: [{ name: 'Bench press', sets: 4, reps: '8-10', restSeconds: 90 }] }, { name: 'Pull', exercises: [{ name: 'Rows', sets: 3, reps: '12' }] }] },
};
const veg = { id: 2, kind: 'DIET', name: 'Veg 1800', active: true, diet: { meals: [{ name: 'Breakfast', time: '08:00', items: ['Oats', 'Milk'] }] } };

describe('staff workout and diet plans (M7.7)', () => {
  it('lists templates by kind and saves a new diet plan with one item per line', async () => {
    const saved: Record<string, unknown>[] = [];
    useServer((config) => {
      if (config.url === '/manage/plan-templates' && config.method === 'get') return { data: [beginner, veg] };
      if (config.url === '/manage/plan-templates' && config.method === 'post') {
        saved.push(body(config));
        return { data: { ...veg, id: 3 } };
      }
    }, ['WORKOUT_PLANS']);
    renderStaff('GYM_OWNER', '/owner/fit-plans?kind=DIET');
    expect(await screen.findByText('Veg 1800')).toBeInTheDocument();
    expect(screen.queryByText('Beginner split')).not.toBeInTheDocument();

    fireEvent.click(screen.getAllByRole('button', { name: /Add diet plan/ })[0]);
    const sheet = await screen.findByRole('dialog');
    fireEvent.change(within(sheet).getByLabelText('Plan name'), { target: { value: 'Protein day' } });
    fireEvent.change(within(sheet).getByLabelText('Meal'), { target: { value: 'Lunch' } });
    fireEvent.change(within(sheet).getByLabelText('Items'), { target: { value: 'Paneer\n\n  Roti \nSalad' } });
    fireEvent.click(within(sheet).getByRole('button', { name: 'Save plan' }));
    await waitFor(() => expect(saved).toHaveLength(1));
    expect(saved[0]).toMatchObject({ kind: 'DIET', name: 'Protein day', active: true, diet: { meals: [{ name: 'Lunch', items: ['Paneer', 'Roti', 'Salad'] }] } });
    expect(saved[0].workout).toBeUndefined();
  });

  it('shows the member plans and gives a plan from member detail with a preview', async () => {
    const assigned: Record<string, unknown>[] = [];
    useServer((config) => {
      if (config.url === '/manage/members/42') return { data: { id: 42, fullName: 'Rahul Sharma', status: 'ACTIVE', branchId: 11, gymId: 1 } };
      if (config.url === '/manage/members/42/plans' && config.method === 'get')
        return { data: [{ id: 7, kind: 'WORKOUT', name: 'Beginner split', startDate: '2026-10-01', assignedByName: 'Neha' }] };
      if (config.url === '/manage/members/42/plans' && config.method === 'post') {
        assigned.push(body(config));
        return { data: { id: 8 } };
      }
      if (config.url === '/manage/plan-templates') return { data: [beginner, veg] };
    }, ['WORKOUT_PLANS']);
    renderStaff('BRANCH_ADMIN', '/branch/members/42/plan');
    const sheet = await screen.findByRole('dialog');
    fireEvent.mouseDown(await within(sheet).findByRole('combobox', {}, { timeout: 15_000 }));
    fireEvent.click(await screen.findByTitle('Veg 1800 · Diet'));
    expect(await within(sheet).findByText('Oats')).toBeInTheDocument();
    fireEvent.click(within(sheet).getByRole('button', { name: 'Give plan' }));
    await waitFor(() => expect(assigned).toHaveLength(1));
    expect(assigned[0]).toMatchObject({ templateId: 2 });
    expect(assigned[0].startDate).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });

  it('shows how often the member ticked the workout done (#11, D78)', async () => {
    useServer((config) => {
      if (config.url === '/manage/members/42') return { data: { id: 42, fullName: 'Rahul Sharma', status: 'ACTIVE', branchId: 11, gymId: 1 } };
      if (config.url === '/manage/members/42/plans') return { data: [{ id: 7, kind: 'WORKOUT', name: 'Beginner split', startDate: '2026-10-01', assignedByName: 'Neha' }] };
      if (config.url === '/manage/members/42/plans/workout/completion')
        return { data: { hasPlan: true, done7: 5, planned7: 7, done30: 18, planned30: 30, doneDates: ['2026-10-27'] } };
      if (config.url === '/manage/members/42/memberships') return { data: [] };
    }, ['WORKOUT_PLANS']);
    renderStaff('BRANCH_ADMIN', '/branch/members/42?tab=membership');
    expect(await screen.findByText('Workouts done: 5 of 7 this week · 18 of 30 in 30 days', {}, { timeout: 15_000 })).toBeInTheDocument();
  });
});
