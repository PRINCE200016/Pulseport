import { lazy, Suspense } from 'react';
import { Outlet, type RouteObject } from 'react-router-dom';
import type { StaffRole } from '../../layouts/roleNav';
import { PageSkeleton } from '../../components/ui/Page';
import { StaffRoleContext } from './api';

const page = <K extends string>(load: () => Promise<Record<K, React.ComponentType>>, name: K) =>
  lazy(() => load().then((m) => ({ default: m[name] })));

const DashboardPage = page(() => import('./DashboardPage'), 'DashboardPage');
const ApprovalsPage = page(() => import('./ApprovalsPage'), 'ApprovalsPage');
const ApproveSheet = page(() => import('./ApproveSheet'), 'ApproveSheet');
const MembersPage = page(() => import('./MembersPage'), 'MembersPage');
const MemberDetailPage = page(() => import('./MemberDetailPage'), 'MemberDetailPage');
const RenewRoute = page(() => import('./RenewSheet'), 'RenewRoute');
const EditMemberSheet = page(() => import('./EditMemberSheet'), 'EditMemberSheet');
const RenewalsPage = page(() => import('./RenewalsPage'), 'RenewalsPage');
const ImportPage = page(() => import('./ImportPage'), 'ImportPage');
const QrPage = page(() => import('./QrPage'), 'QrPage');
const AnnouncementsPage = page(() => import('./AnnouncementsPage'), 'AnnouncementsPage');
const AnnouncementCreateSheet = page(() => import('./AnnouncementsPage'), 'AnnouncementCreateSheet');
const AttendancePage = page(() => import('./AttendancePage'), 'AttendancePage');
const InactiveMembersPage = page(() => import('./InactiveMembersPage'), 'InactiveMembersPage');
const TransfersPage = page(() => import('./TransferPage'), 'TransfersPage');

/**
 * Screens shared by the Owner and Branch shells (Design.md 8.4): one design, mounted under each
 * role's prefix. The role changes scope, columns and filters, not the design.
 */
export const staffRoutes = (role: Exclude<StaffRole, 'PLATFORM_ADMIN'>): RouteObject[] => [
  {
    element: (
      <StaffRoleContext.Provider value={role}>
        <Suspense fallback={<PageSkeleton variant="list" />}>
          <Outlet />
        </Suspense>
      </StaffRoleContext.Provider>
    ),
    children: [
      { index: true, element: <DashboardPage /> },
      { path: 'approvals', element: <ApprovalsPage />, children: [{ path: ':memberId/approve', element: <ApproveSheet /> }] },
      { path: 'members', element: <MembersPage /> },
      {
        path: 'members/:id',
        element: <MemberDetailPage />,
        children: [
          { path: 'renew', element: <RenewRoute /> },
          { path: 'edit', element: <EditMemberSheet /> },
        ],
      },
      { path: 'renewals', element: <RenewalsPage /> },
      { path: 'import', element: <ImportPage /> },
      { path: 'inactive', element: <InactiveMembersPage /> },
      { path: 'attendance', element: <AttendancePage /> },
      { path: 'announcements', element: <AnnouncementsPage />, children: [{ path: 'new', element: <AnnouncementCreateSheet /> }] },
      ...(role === 'BRANCH_ADMIN' ? [{ path: 'qr', element: <QrPage /> }] : [{ path: 'transfers', element: <TransfersPage /> }]),
    ],
  },
];
