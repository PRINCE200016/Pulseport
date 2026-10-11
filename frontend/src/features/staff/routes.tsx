import type { RouteObject } from 'react-router-dom';
import type { StaffRole } from '../../layouts/roleNav';
import { planned } from '../planned';

/**
 * Screens shared by the Owner and Branch shells (Design.md 8.4): one design, mounted under each
 * role's prefix. The role changes scope, columns and filters, not the design.
 */
export const staffRoutes = (role: Exclude<StaffRole, 'PLATFORM_ADMIN'>): RouteObject[] => [
  ...planned('F3', ['', 'approvals', 'approvals/:memberId/approve', 'members', 'members/:id', 'members/:id/renew',
    'members/:id/edit', 'renewals', 'import']),
  ...(role === 'BRANCH_ADMIN' ? planned('F3', ['qr']) : []),
];
