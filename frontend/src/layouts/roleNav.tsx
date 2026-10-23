import type { ReactNode } from 'react';
import {
  AuditOutlined,
  BarChartOutlined,
  BranchesOutlined,
  CalendarOutlined,
  CheckSquareOutlined,
  ClockCircleOutlined,
  CommentOutlined,
  CreditCardOutlined,
  DeleteOutlined,
  DollarOutlined,
  FireOutlined,
  GiftOutlined,
  HomeOutlined,
  IdcardOutlined,
  LineChartOutlined,
  MessageOutlined,
  NotificationOutlined,
  PictureOutlined,
  ProfileOutlined,
  QrcodeOutlined,
  ReloadOutlined,
  ScheduleOutlined,
  SettingOutlined,
  ShopOutlined,
  SolutionOutlined,
  SwapOutlined,
  TeamOutlined,
  ThunderboltOutlined,
  UserAddOutlined,
  WhatsAppOutlined,
  UserDeleteOutlined,
  UploadOutlined,
} from '@ant-design/icons';
import type { UserRole } from '../store/authStore';

export type StaffRole = Exclude<UserRole, 'MEMBER'>;

export type NavGroup = 'operations' | 'members' | 'insights' | 'setup' | 'catalogue' | 'settings';

/** More sheet group order (D46). */
export const NAV_GROUPS: NavGroup[] = ['operations', 'members', 'insights', 'catalogue', 'setup', 'settings'];

export interface NavItem {
  to: string;
  /** i18n key for the full label (sider, More sheet). */
  labelKey: string;
  /** i18n key for the short label (bottom nav, rail). */
  shortKey?: string;
  icon: ReactNode;
  /** One of the four bottom-nav destinations on phone (Design.md 6.4). */
  primary?: boolean;
  /** The More sheet group (D46); primary items have none. */
  group?: NavGroup;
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
    { to: '/platform/plans', labelKey: 'nav.subscriptionPlans', icon: <CreditCardOutlined />, group: 'catalogue' },
    { to: '/platform/workout-types', labelKey: 'nav.workoutTypes', icon: <FireOutlined />, group: 'catalogue' },
    { to: '/platform/buddy-templates', labelKey: 'nav.buddyTemplates', icon: <MessageOutlined />, group: 'catalogue' },
    { to: '/platform/ai-usage', labelKey: 'nav.aiUsage', icon: <LineChartOutlined />, group: 'insights' },
    { to: '/platform/pulsy', labelKey: 'nav.pulsy', icon: <CommentOutlined />, group: 'insights' },
    { to: '/platform/audit-log', labelKey: 'nav.auditLog', icon: <AuditOutlined />, group: 'insights' },
    { to: '/platform/settings', labelKey: 'nav.settings', icon: <SettingOutlined />, group: 'settings' },
  ],
  GYM_OWNER: [
    { to: '/owner', labelKey: 'nav.dashboard', shortKey: 'nav.home', icon: <HomeOutlined />, primary: true },
    { to: '/owner/approvals', labelKey: 'nav.approvals', icon: <CheckSquareOutlined />, primary: true },
    { to: '/owner/members', labelKey: 'nav.members', icon: <TeamOutlined />, primary: true },
    { to: '/owner/renewals', labelKey: 'nav.renewals', icon: <ReloadOutlined />, primary: true },
    { to: '/owner/enquiries', labelKey: 'nav.enquiries', icon: <UserAddOutlined />, group: 'operations' },
    { to: '/owner/whatsapp', labelKey: 'nav.whatsapp', icon: <WhatsAppOutlined />, group: 'operations' },
    { to: '/owner/training', labelKey: 'nav.training', icon: <ThunderboltOutlined />, group: 'members' },
    { to: '/owner/referrals', labelKey: 'nav.referrals', icon: <GiftOutlined />, group: 'members' },
    { to: '/owner/fit-plans', labelKey: 'nav.fitPlans', icon: <ProfileOutlined />, group: 'members' },
    { to: '/owner/classes', labelKey: 'nav.classes', icon: <ScheduleOutlined />, group: 'operations' },
    { to: '/owner/pulsy', labelKey: 'nav.pulsy', icon: <CommentOutlined />, group: 'insights' },
    { to: '/owner/import', labelKey: 'nav.bulkImport', icon: <UploadOutlined />, group: 'operations' },
    { to: '/owner/inactive-members', labelKey: 'nav.inactiveMembers', icon: <UserDeleteOutlined />, group: 'members' },
    { to: '/owner/attendance', labelKey: 'nav.attendance', icon: <CalendarOutlined />, group: 'operations' },
    { to: '/owner/announcements', labelKey: 'nav.announcements', icon: <NotificationOutlined />, group: 'operations' },
    { to: '/owner/delete-requests', labelKey: 'nav.deleteRequests', icon: <DeleteOutlined />, group: 'members' },
    { to: '/owner/transfers', labelKey: 'nav.transfers', icon: <SwapOutlined />, group: 'members' },
    { to: '/owner/staff-attendance', labelKey: 'nav.staffAttendance', icon: <ClockCircleOutlined />, group: 'operations' },
    { to: '/owner/money', labelKey: 'nav.money', icon: <DollarOutlined />, group: 'insights' },
    { to: '/owner/reports', labelKey: 'nav.reports', icon: <BarChartOutlined />, group: 'insights' },
    { to: '/owner/branches', labelKey: 'nav.branches', icon: <BranchesOutlined />, groupStart: true, group: 'setup' },
    { to: '/owner/branch-admins', labelKey: 'nav.branchAdmins', icon: <IdcardOutlined />, group: 'setup' },
    { to: '/owner/plans', labelKey: 'nav.membershipPlans', icon: <CreditCardOutlined />, group: 'setup' },
    { to: '/owner/gym', labelKey: 'nav.gymProfile', icon: <ShopOutlined />, groupStart: true, group: 'setup' },
    { to: '/owner/gym-page', labelKey: 'nav.gymPage', icon: <PictureOutlined />, group: 'setup' },
    { to: '/owner/subscription', labelKey: 'nav.mySubscription', icon: <SettingOutlined />, group: 'setup' },
  ],
  BRANCH_ADMIN: [
    { to: '/branch', labelKey: 'nav.dashboard', shortKey: 'nav.home', icon: <HomeOutlined />, primary: true },
    { to: '/branch/approvals', labelKey: 'nav.approvals', icon: <CheckSquareOutlined />, primary: true },
    { to: '/branch/members', labelKey: 'nav.members', icon: <TeamOutlined />, primary: true },
    { to: '/branch/renewals', labelKey: 'nav.renewals', icon: <ReloadOutlined />, primary: true },
    { to: '/branch/enquiries', labelKey: 'nav.enquiries', icon: <UserAddOutlined />, group: 'operations' },
    { to: '/branch/whatsapp', labelKey: 'nav.whatsapp', icon: <WhatsAppOutlined />, group: 'operations' },
    { to: '/branch/training', labelKey: 'nav.training', icon: <ThunderboltOutlined />, group: 'members' },
    { to: '/branch/referrals', labelKey: 'nav.referrals', icon: <GiftOutlined />, group: 'members' },
    { to: '/branch/fit-plans', labelKey: 'nav.fitPlans', icon: <ProfileOutlined />, group: 'members' },
    { to: '/branch/classes', labelKey: 'nav.classes', icon: <ScheduleOutlined />, group: 'operations' },
    { to: '/branch/pulsy', labelKey: 'nav.pulsy', icon: <CommentOutlined />, group: 'insights' },
    { to: '/branch/import', labelKey: 'nav.bulkImport', icon: <UploadOutlined />, group: 'operations' },
    { to: '/branch/inactive-members', labelKey: 'nav.inactiveMembers', icon: <UserDeleteOutlined />, group: 'members' },
    { to: '/branch/attendance', labelKey: 'nav.attendance', icon: <CalendarOutlined />, group: 'operations' },
    { to: '/branch/announcements', labelKey: 'nav.announcements', icon: <NotificationOutlined />, group: 'operations' },
    { to: '/branch/delete-requests', labelKey: 'nav.deleteRequests', icon: <DeleteOutlined />, group: 'members' },
    { to: '/branch/staff-attendance', labelKey: 'nav.staffAttendance', icon: <ClockCircleOutlined />, group: 'operations' },
    { to: '/branch/qr', labelKey: 'nav.qrPoster', icon: <QrcodeOutlined />, group: 'operations' },
  ],
};

/** The area home matches only itself; other items also match their sub-pages. */
export const isActive = (item: NavItem, pathname: string, home: string): boolean =>
  item.to === home ? pathname === home : pathname === item.to || pathname.startsWith(`${item.to}/`);
