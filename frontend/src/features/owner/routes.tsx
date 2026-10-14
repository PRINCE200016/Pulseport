import type { RouteObject } from 'react-router-dom';

// Each page loads on demand; create/edit sheets are child routes over their list or detail page,
// so Back closes them (Design.md 6.5, 7.1).
const branches = () => import('./BranchesPage');
const admins = () => import('./BranchAdminsPage');
const plans = () => import('./PlansPage');

/** Owner-only /owner/* children (Design.md 8.3). Shared staff screens come from features/staff. */
export const ownerRoutes: RouteObject[] = [
  {
    path: 'branches',
    lazy: async () => ({ Component: (await branches()).BranchesList }),
    children: [{ path: 'new', lazy: async () => ({ Component: (await branches()).BranchCreateSheet }) }],
  },
  {
    path: 'branches/:id',
    lazy: async () => ({ Component: (await branches()).BranchDetail }),
    children: [{ path: 'edit', lazy: async () => ({ Component: (await branches()).BranchEditSheet }) }],
  },
  {
    path: 'branch-admins',
    lazy: async () => ({ Component: (await admins()).BranchAdminsList }),
    children: [{ path: 'new', lazy: async () => ({ Component: (await admins()).BranchAdminCreateSheet }) }],
  },
  {
    path: 'branch-admins/:id',
    lazy: async () => ({ Component: (await admins()).BranchAdminDetail }),
    children: [{ path: 'edit', lazy: async () => ({ Component: (await admins()).BranchAdminEditSheet }) }],
  },
  {
    path: 'plans',
    lazy: async () => ({ Component: (await plans()).PlansList }),
    children: [
      { path: 'new', lazy: async () => ({ Component: (await plans()).PlanCreateSheet }) },
      { path: ':id', lazy: async () => ({ Component: (await plans()).PlanEditSheet }) },
    ],
  },
  { path: 'gym', lazy: async () => ({ Component: (await import('./GymProfilePage')).GymProfilePage }) },
  { path: 'gym-page', lazy: async () => ({ Component: (await import('./GymPagePage')).GymPagePage }) },
  { path: 'transfers', lazy: async () => ({ Component: (await import('./TransfersPage')).TransfersPage }) },
  { path: 'reports', lazy: async () => ({ Component: (await import('./ReportsPage')).ReportsPage }) },
  { path: 'subscription', lazy: async () => ({ Component: (await import('./SubscriptionPage')).SubscriptionPage }) },
];
