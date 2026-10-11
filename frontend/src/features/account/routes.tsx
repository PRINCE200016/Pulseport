import type { RouteObject } from 'react-router-dom';
import { planned } from '../planned';

/** Shared by every signed-in role (Design.md 8.6): notifications and the voluntary password change. */
export const accountRoutes = (): RouteObject[] => planned('F2', ['notifications', 'account/password']);
