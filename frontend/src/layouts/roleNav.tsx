import type { ReactNode } from 'react';
import {
  AuditOutlined,
  BarChartOutlined,
  BranchesOutlined,
  CalendarOutlined,
  CheckSquareOutlined,
  CommentOutlined,
  CreditCardOutlined,
  DeleteOutlined,
  FireOutlined,
  HomeOutlined,
  IdcardOutlined,
  LineChartOutlined,
  MessageOutlined,
  NotificationOutlined,
  PictureOutlined,
  QrcodeOutlined,
  ReloadOutlined,
  SettingOutlined,
  ShopOutlined,
  SolutionOutlined,
  SwapOutlined,
  TeamOutlined,
  UserDeleteOutlined,
  UploadOutlined,
} from '@ant-design/icons';
import type { UserRole } from '../store/authStore';

export type StaffRole = Exclude<UserRole, 'MEMBER'>;

export interface NavItem {
  to: string;
  /** i18n key for the full label (sider, More sheet). */
  labelKey: string;
  /** i18n key for the short label (bottom nav, rail). */
  shortKey?: string;
  icon: ReactNode;
  /** One of the four bottom-nav destinations on phone (Design.md 6.4). */
  primary?: boolean;
  /** Starts a new group in the sider (a divider above it). */
  groupStart?: boolean;
}

/** Navigation per staff role, in sider order (Design.md 6.4). */
export const ROLE_NAV: Record<StaffRole, NavItem[]> = {
  PLATFORM_ADMIN: [
    { to: '/platform', labelKey: 'nav.dashboard', shortKey: 'nav.home', icon: <HomeOutlined />, primary: true },
    { to: '/platform/gym-requests', labelKey: 'nav.gymRequests', shortKey: 'nav.requests', icon: <SolutionOutlined />, primary: true },
    { to: '/platform/gyms', labelKey: 'nav.gyms', icon: <ShopOutlined />, primary: true },
    { to: '/platform/renewals', labelKey: 'nav.renewalsDue', shortKey: 'nav.renewals', icon: <ReloadOutlined />, primary: true },
    { to: '/platform/plans', labelKey: 'nav.subscriptionPlans', icon: <CreditCardOutlined /> },
    { to: '/platform/workout-types', labelKey: 'nav.workoutTypes', icon: <FireOutlined /> },
    { to: '/platform/buddy-templates', labelKey: 'nav.buddyTemplates', icon: <MessageOutlined /> },
    { to: '/platform/ai-usage', labelKey: 'nav.aiUsage', icon: <LineChartOutlined /> },
    { to: '/platform/pulsy', labelKey: 'nav.pulsy', icon: <CommentOutlined /> },
    { to: '/platform/audit-log', labelKey: 'nav.auditLog', icon: <AuditOutlined /> },
    { to: '/platform/settings', labelKey: 'nav.settings', icon: <SettingOutlined /> },
  ],
  GYM_OWNER: [
    { to: '/owner', labelKey: 'nav.dashboard', shortKey: 'nav.home', icon: <HomeOutlined />, primary: true },
    { to: '/owner/approvals', labelKey: 'nav.approvals', icon: <CheckSquareOutlined />, primary: true },
    { to: '/owner/members', labelKey: 'nav.members', icon: <TeamOutlined />, primary: true },
    { to: '/owner/renewals', labelKey: 'nav.renewals', icon: <ReloadOutlined />, primary: true },
    { to: '/owner/pulsy', labelKey: 'nav.pulsy', icon: <CommentOutlined /> },
    { to: '/owner/import', labelKey: 'nav.bulkImport', icon: <UploadOutlined /> },
    { to: '/owner/inactive-members', labelKey: 'nav.inactiveMembers', icon: <UserDeleteOutlined /> },
    { to: '/owner/attendance', labelKey: 'nav.attendance', icon: <CalendarOutlined /> },
    { to: '/owner/announcements', labelKey: 'nav.announcements', icon: <NotificationOutlined /> },
    { to: '/owner/delete-requests', labelKey: 'nav.deleteRequests', icon: <DeleteOutlined /> },
    { to: '/owner/transfers', labelKey: 'nav.transfers', icon: <SwapOutlined /> },
    { to: '/owner/reports', labelKey: 'nav.reports', icon: <BarChartOutlined /> },
    { to: '/owner/branches', labelKey: 'nav.branches', icon: <BranchesOutlined />, groupStart: true },
    { to: '/owner/branch-admins', labelKey: 'nav.branchAdmins', icon: <IdcardOutlined /> },
    { to: '/owner/plans', labelKey: 'nav.membershipPlans', icon: <CreditCardOutlined /> },
    { to: '/owner/gym', labelKey: 'nav.gymProfile', icon: <ShopOutlined />, groupStart: true },
    { to: '/owner/gym-page', labelKey: 'nav.gymPage', icon: <PictureOutlined /> },
    { to: '/owner/subscription', labelKey: 'nav.mySubscription', icon: <SettingOutlined /> },
  ],
  BRANCH_ADMIN: [
    { to: '/branch', labelKey: 'nav.dashboard', shortKey: 'nav.home', icon: <HomeOutlined />, primary: true },
    { to: '/branch/approvals', labelKey: 'nav.approvals', icon: <CheckSquareOutlined />, primary: true },
    { to: '/branch/members', labelKey: 'nav.members', icon: <TeamOutlined />, primary: true },
    { to: '/branch/renewals', labelKey: 'nav.renewals', icon: <ReloadOutlined />, primary: true },
    { to: '/branch/pulsy', labelKey: 'nav.pulsy', icon: <CommentOutlined /> },
    { to: '/branch/import', labelKey: 'nav.bulkImport', icon: <UploadOutlined /> },
    { to: '/branch/inactive-members', labelKey: 'nav.inactiveMembers', icon: <UserDeleteOutlined /> },
    { to: '/branch/attendance', labelKey: 'nav.attendance', icon: <CalendarOutlined /> },
    { to: '/branch/announcements', labelKey: 'nav.announcements', icon: <NotificationOutlined /> },
    { to: '/branch/delete-requests', labelKey: 'nav.deleteRequests', icon: <DeleteOutlined /> },
    { to: '/branch/qr', labelKey: 'nav.qrPoster', icon: <QrcodeOutlined /> },
  ],
};

/** The area home matches only itself; other items also match their sub-pages. */
export const isActive = (item: NavItem, pathname: string, home: string): boolean =>
  item.to === home ? pathname === home : pathname === item.to || pathname.startsWith(`${item.to}/`);
