import type { RouteObject } from 'react-router-dom';
import { planned } from '../planned';

/** Public pages in PublicLayout (Design.md 8.1). The landing page uses the wide layout. */
export const landingRoutes: RouteObject[] = planned('F2', ['/']);
export const publicRoutes: RouteObject[] = planned('F2', ['/login', '/forgot-password', '/set-password', '/change-password', '/register-gym/:token']);
