import { lazy, Suspense, type ComponentType, type LazyExoticComponent } from 'react';
import type { RouteObject } from 'react-router-dom';
import { PageSkeleton } from '../../components/ui/Page';
import { memberRoutes } from '../member/routes';

const screen = <K extends string>(load: () => Promise<Record<K, ComponentType>>, name: K) => lazy(() => load().then((m) => ({ default: m[name] })));
const screens = {
  today: screen(() => import('./TodayScreen'), 'TodayScreen'),
  log: screen(() => import('./LogScreen'), 'LogScreen'),
  journey: screen(() => import('./JourneyScreen'), 'JourneyScreen'),
  workout: screen(() => import('./WorkoutPlayer'), 'WorkoutPlayer'),
  stats: screen(() => import('./StatsScreen'), 'StatsScreen'),
  punched: screen(() => import('./PunchedScreen'), 'PunchedScreen'),
};
const page = (Page: LazyExoticComponent<ComponentType>, skeleton: 'memberHome' | 'form' | 'detail' = 'detail') => (
  <Suspense fallback={<PageSkeleton variant={skeleton} />}>
    <Page />
  </Suspense>
);

/** /app/* in the Android app (v3): its own Today, Log, Journey, Workout and Stats; every other member page stays. */
export const memberAppRoutes: RouteObject[] = [
  { index: true, element: page(screens.today, 'memberHome') },
  { path: 'log', element: page(screens.log, 'form') },
  { path: 'journey', element: page(screens.journey) },
  { path: 'workout', element: page(screens.workout) },
  { path: 'stats', element: page(screens.stats) },
  { path: 'punched', element: page(screens.punched) },
  ...memberRoutes.filter((r) => !r.index && r.path !== 'log'),
];
