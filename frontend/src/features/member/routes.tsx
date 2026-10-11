import type { RouteObject } from 'react-router-dom';
import { planned } from '../planned';

/** /app/* children (Design.md 8.5) and the public join page. */
export const memberRoutes: RouteObject[] = planned('F4', ['', 'log', 'buddy', 'progress', 'me', 'me/edit', 'me/goals',
  'me/membership', 'me/settings', 'me/password']);
export const joinRoutes: RouteObject[] = planned('F4', ['/join/:branchQrToken']);
