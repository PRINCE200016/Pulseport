import { lazy, Suspense, type ComponentType } from 'react';
import type { RouteObject } from 'react-router-dom';
import { PageSkeleton } from '../../components/ui/Page';

type Variant = Parameters<typeof PageSkeleton>[0]['variant'];

/** Lazily loaded screen with a skeleton shaped like it (Design.md 7.1 PageSkeleton); sheets (null) load over their page. */
const page = (load: () => Promise<{ default: ComponentType }>, variant: Variant | null = 'list') => {
  const Screen = lazy(load);
  return (
    <Suspense fallback={variant && <PageSkeleton variant={variant} />}>
      <Screen />
    </Suspense>
  );
};

const named = <K extends string>(load: () => Promise<Record<K, ComponentType>>, name: K) => () => load().then((m) => ({ default: m[name] }));

const gymRequests = () => import('./GymRequests');
const plans = () => import('./Plans');
const workoutTypes = () => import('./WorkoutTypes');
const buddyTemplates = () => import('./BuddyTemplates');

/** /platform/* children (Design.md 8.2). Sheets are child routes so Back closes them. */
export const platformRoutes: RouteObject[] = [
  { index: true, element: page(() => import('./Dashboard'), 'dashboard') },
  {
    path: 'gym-requests',
    element: page(gymRequests),
    children: [{ path: ':gymId', element: page(named(gymRequests, 'GymRequestDetail'), 'detail') }],
  },
  {
    path: 'gyms',
    element: page(() => import('./Gyms')),
    children: [{ path: 'new', element: page(named(() => import('./AddGymSheet'), 'AddGymSheet'), null) }],
  },
  {
    path: 'gyms/:gymId',
    element: page(() => import('./GymDetail'), 'detail'),
    children: [{ path: 'renew', element: page(() => import('./RenewSheet'), null) }],
  },
  { path: 'renewals', element: page(() => import('./Renewals')) },
  {
    path: 'plans',
    element: page(plans),
    children: [
      { path: 'new', element: page(named(plans, 'PlanSheet'), null) },
      { path: ':id', element: page(named(plans, 'PlanSheet'), null) },
    ],
  },
  {
    path: 'workout-types',
    element: page(workoutTypes),
    children: [
      { path: 'new', element: page(named(workoutTypes, 'WorkoutTypeSheet'), null) },
      { path: ':id', element: page(named(workoutTypes, 'WorkoutTypeSheet'), null) },
    ],
  },
  {
    path: 'buddy-templates',
    element: page(buddyTemplates),
    children: [
      { path: 'new', element: page(named(buddyTemplates, 'BuddyTemplateSheet'), null) },
      { path: ':id', element: page(named(buddyTemplates, 'BuddyTemplateSheet'), null) },
    ],
  },
  { path: 'ai-usage', element: page(() => import('./AiUsage')) },
  { path: 'pulsy', element: page(() => import('../staffBuddy/StaffPulsyPage')) },
  { path: 'audit-log', element: page(() => import('./AuditLog')) },
  { path: 'settings', element: page(() => import('./Settings'), 'form') },
];
