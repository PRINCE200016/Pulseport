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
const AddMemberSheet = page(() => import('./AddMemberSheet'), 'AddMemberSheet');
const MemberDetailPage = page(() => import('./MemberDetailPage'), 'MemberDetailPage');
const RenewRoute = page(() => import('./RenewSheet'), 'RenewRoute');
const EditMemberSheet = page(() => import('./EditMemberSheet'), 'EditMemberSheet');
const RenewalsPage = page(() => import('./RenewalsPage'), 'RenewalsPage');
const ImportPage = page(() => import('./ImportPage'), 'ImportPage');
const QrPage = page(() => import('./QrPage'), 'QrPage');
const InactiveMembersPage = page(() => import('./InactiveMembersPage'), 'InactiveMembersPage');
const AnnouncementsPage = page(() => import('./AnnouncementsPage'), 'AnnouncementsPage');
const AnnouncementSheet = page(() => import('./AnnouncementsPage'), 'AnnouncementSheet');
const AttendancePage = page(() => import('./AttendancePage'), 'AttendancePage');
const TransferSheet = page(() => import('./TransferSheet'), 'TransferSheet');
const DeletionRequestsPage = page(() => import('./DeletionRequestsPage'), 'DeletionRequestsPage');
const StaffPulsyPage = page(() => import('../staffBuddy/StaffPulsyPage'), 'StaffPulsyPage');
const EnquiriesPage = page(() => import('./EnquiriesPage'), 'EnquiriesPage');
const FreezeSheet = page(() => import('./FreezeSheet'), 'FreezeSheet');
const TrainingPage = page(() => import('./TrainingPage'), 'TrainingPage');
const TrainerSheet = page(() => import('./TrainingPage'), 'TrainerSheet');
const PtPackageSheet = page(() => import('./TrainingPage'), 'PtPackageSheet');
const SellPtSheet = page(() => import('./MemberTraining'), 'SellPtSheet');
const ClassesPage = page(() => import('./ClassesPage'), 'ClassesPage');
const ClassSheet = page(() => import('./ClassesPage'), 'ClassSheet');
const RosterSheet = page(() => import('./ClassesPage'), 'RosterSheet');
const FitPlansPage = page(() => import('./FitPlansPage'), 'FitPlansPage');
const PlanTemplateSheet = page(() => import('./FitPlansPage'), 'PlanTemplateSheet');
const AssignPlanSheet = page(() => import('./FitPlansPage'), 'AssignPlanSheet');
const ReferralsPage = page(() => import('./ReferralsPage'), 'ReferralsPage');
const StaffAttendancePage = page(() => import('./StaffAttendancePage'), 'StaffAttendancePage');
const StaffMemberSheet = page(() => import('./StaffAttendancePage'), 'StaffMemberSheet');
const StaffDaysSheet = page(() => import('./StaffAttendancePage'), 'StaffDaysSheet');
const MoneyPage = page(() => import('./MoneyPage'), 'MoneyPage');
const ExpensesPage = page(() => import('./ExpensesPage'), 'ExpensesPage');
const ExpenseSheet = page(() => import('./ExpensesPage'), 'ExpenseSheet');
const EnquirySheet = page(() => import('./EnquiriesPage'), 'EnquirySheet');
const EnquiryDetailSheet = page(() => import('./EnquiriesPage'), 'EnquiryDetailSheet');
const WhatsappPage = page(() => import('./WhatsappPage'), 'WhatsappPage');
const WhatsappTemplatesSheet = page(() => import('./WhatsappPage'), 'WhatsappTemplatesSheet');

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
      { path: 'members', element: <MembersPage />, children: [{ path: 'new', element: <AddMemberSheet /> }] },
      {
        path: 'members/:id',
        element: <MemberDetailPage />,
        children: [
          { path: 'renew', element: <RenewRoute /> },
          { path: 'edit', element: <EditMemberSheet /> },
          { path: 'freeze', element: <FreezeSheet /> },
          { path: 'pt', element: <SellPtSheet /> },
          { path: 'plan', element: <AssignPlanSheet /> },
          ...(role === 'GYM_OWNER' ? [{ path: 'transfer', element: <TransferSheet /> }] : []),
        ],
      },
      { path: 'renewals', element: <RenewalsPage /> },
      { path: 'import', element: <ImportPage /> },
      { path: 'inactive-members', element: <InactiveMembersPage /> },
      { path: 'announcements', element: <AnnouncementsPage />, children: [{ path: 'new', element: <AnnouncementSheet /> }] },
      { path: 'attendance', element: <AttendancePage /> },
      { path: 'delete-requests', element: <DeletionRequestsPage /> },
      { path: 'pulsy', element: <StaffPulsyPage /> },
      { path: 'referrals', element: <ReferralsPage /> },
      {
        path: 'fit-plans',
        element: <FitPlansPage />,
        children: [
          { path: 'new', element: <PlanTemplateSheet /> },
          { path: 'edit/:id', element: <PlanTemplateSheet /> },
        ],
      },
      {
        path: 'classes',
        element: <ClassesPage />,
        children: [
          { path: 'new', element: <ClassSheet /> },
          { path: 'edit/:id', element: <ClassSheet /> },
          { path: 'roster/:id/:date', element: <RosterSheet /> },
        ],
      },
      {
        path: 'training',
        element: <TrainingPage />,
        children: [
          { path: 'trainers/new', element: <TrainerSheet /> },
          { path: 'trainers/:id', element: <TrainerSheet /> },
          ...(role === 'GYM_OWNER'
            ? [
                { path: 'packages/new', element: <PtPackageSheet /> },
                { path: 'packages/:id', element: <PtPackageSheet /> },
              ]
            : []),
        ],
      },
      {
        path: 'enquiries',
        element: <EnquiriesPage />,
        children: [
          { path: 'new', element: <EnquirySheet /> },
          { path: ':id', element: <EnquiryDetailSheet /> },
          { path: ':id/edit', element: <EnquirySheet /> },
        ],
      },
      {
        path: 'staff-attendance',
        element: <StaffAttendancePage />,
        children: [
          { path: ':id', element: <StaffDaysSheet /> },
          ...(role === 'GYM_OWNER'
            ? [
                { path: 'new', element: <StaffMemberSheet /> },
                { path: ':id/edit', element: <StaffMemberSheet /> },
              ]
            : []),
        ],
      },
      ...(role === 'GYM_OWNER'
        ? [
            { path: 'money', element: <MoneyPage /> },
            {
              path: 'expenses',
              element: <ExpensesPage />,
              children: [
                { path: 'new', element: <ExpenseSheet /> },
                { path: ':id', element: <ExpenseSheet /> },
              ],
            },
          ]
        : []),
      {
        path: 'whatsapp',
        element: <WhatsappPage />,
        children: [{ path: 'templates', element: <WhatsappTemplatesSheet /> }],
      },
      ...(role === 'BRANCH_ADMIN' ? [{ path: 'qr', element: <QrPage /> }] : []),
    ],
  },
];
