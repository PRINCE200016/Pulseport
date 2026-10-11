import type { RouteObject } from 'react-router-dom';
import { planned } from '../planned';

/** Owner-only /owner/* children (Design.md 8.3). Shared staff screens come from features/staff. */
export const ownerRoutes: RouteObject[] = planned('F3', ['branches', 'branches/new', 'branches/:id', 'branch-admins',
  'branch-admins/new', 'branch-admins/:id', 'plans', 'plans/new', 'plans/:id', 'gym', 'subscription']);
