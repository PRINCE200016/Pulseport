import type { RouteObject } from 'react-router-dom';
import { planned } from '../planned';

/** /platform/* children (Design.md 8.2). */
export const platformRoutes: RouteObject[] = planned('F2', ['', 'gym-requests', 'gym-requests/:gymId', 'gyms', 'gyms/:gymId',
  'gyms/:gymId/renew', 'renewals', 'plans', 'plans/new', 'plans/:id', 'workout-types', 'workout-types/new', 'workout-types/:id',
  'audit-log', 'settings']);
