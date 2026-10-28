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
  WalletOutlined,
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

export type NavGroup = 'people' | 'desk' | 'grow' | 'money' | 'operations' | 'members' | 'insights' | 'setup' | 'catalogue' | 'settings';

/** More sheet group order (D46; gym staff groups D63). */
export const NAV_GROUPS: NavGroup[] = ['people', 'desk', 'grow', 'money', 'operations', 'members', 'insights', 'catalogue', 'setup', 'settings'];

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
  /** i18n key of the one-line description in the More sheet (D63). */
  descKey?: string;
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
  // Gym staff (D63): Home, Approvals, Attendance, Renewals as tabs; More is grouped with descriptions
  GYM_OWNER: [
    { to: '/owner', labelKey: 'nav.dashboard', shortKey: 'nav.home', icon: <HomeOutlined />, primary: true },
    { to: '/owner/approvals', labelKey: 'nav.approvals', icon: <CheckSquareOutlined />, primary: true },
    { to: '/owner/attendance', labelKey: 'nav.attendance', icon: <CalendarOutlined />, primary: true },
    { to: '/owner/renewals', labelKey: 'nav.renewals', icon: <ReloadOutlined />, primary: true },
    // People
    { to: '/owner/members', labelKey: 'nav.members', icon: <TeamOutlined />, group: 'people', descKey: 'nav.desc.members', groupStart: true },
    { to: '/owner/enquiries', labelKey: 'nav.enquiries', icon: <UserAddOutlined />, group: 'people', descKey: 'nav.desc.enquiries' },
    { to: '/owner/inactive-members', labelKey: 'nav.inactiveMembers', icon: <UserDeleteOutlined />, group: 'people', descKey: 'nav.desc.inactiveMembers' },
    { to: '/owner/transfers', labelKey: 'nav.transfers', icon: <SwapOutlined />, group: 'people', descKey: 'nav.desc.transfers' },
    { to: '/owner/delete-requests', labelKey: 'nav.deleteRequests', icon: <DeleteOutlined />, group: 'people', descKey: 'nav.desc.deleteRequests' },
    // Daily desk
    { to: '/owner/classes', labelKey: 'nav.classes', icon: <ScheduleOutlined />, group: 'desk', descKey: 'nav.desc.classes', groupStart: true },
    { to: '/owner/training', labelKey: 'nav.training', icon: <ThunderboltOutlined />, group: 'desk', descKey: 'nav.desc.training' },
    { to: '/owner/staff-attendance', labelKey: 'nav.staffAttendance', icon: <ClockCircleOutlined />, group: 'desk', descKey: 'nav.desc.staffAttendance' },
    // Grow
    { to: '/owner/whatsapp', labelKey: 'nav.whatsapp', icon: <WhatsAppOutlined />, group: 'grow', descKey: 'nav.desc.whatsapp', groupStart: true },
    { to: '/owner/referrals', labelKey: 'nav.referrals', icon: <GiftOutlined />, group: 'grow', descKey: 'nav.desc.referrals' },
    { to: '/owner/announcements', labelKey: 'nav.announcements', icon: <NotificationOutlined />, group: 'grow', descKey: 'nav.desc.announcements' },
    { to: '/owner/fit-plans', labelKey: 'nav.fitPlans', icon: <ProfileOutlined />, group: 'grow', descKey: 'nav.desc.fitPlans' },
    // Money and insights
    { to: '/owner/money', labelKey: 'nav.money', icon: <DollarOutlined />, group: 'money', descKey: 'nav.desc.money', groupStart: true },
    { to: '/owner/expenses', labelKey: 'nav.expenses', icon: <WalletOutlined />, group: 'money', descKey: 'nav.desc.expenses' },
    { to: '/owner/reports', labelKey: 'nav.reports', icon: <BarChartOutlined />, group: 'money', descKey: 'nav.desc.reports' },
    { to: '/owner/pulsy', labelKey: 'nav.pulsy', icon: <CommentOutlined />, group: 'money', descKey: 'nav.desc.pulsy' },
    // Setup
    { to: '/owner/branches', labelKey: 'nav.branches', icon: <BranchesOutlined />, group: 'setup', descKey: 'nav.desc.branches', groupStart: true },
    { to: '/owner/branch-admins', labelKey: 'nav.branchAdmins', icon: <IdcardOutlined />, group: 'setup', descKey: 'nav.desc.branchAdmins' },
    { to: '/owner/plans', labelKey: 'nav.membershipPlans', icon: <CreditCardOutlined />, group: 'setup', descKey: 'nav.desc.membershipPlans' },
    { to: '/owner/gym', labelKey: 'nav.gymProfile', icon: <ShopOutlined />, group: 'setup', descKey: 'nav.desc.gymProfile' },
    { to: '/owner/gym-page', labelKey: 'nav.gymPage', icon: <PictureOutlined />, group: 'setup', descKey: 'nav.desc.gymPage' },
    { to: '/owner/subscription', labelKey: 'nav.mySubscription', icon: <SettingOutlined />, group: 'setup', descKey: 'nav.desc.mySubscription' },
    { to: '/owner/import', labelKey: 'nav.bulkImport', icon: <UploadOutlined />, group: 'setup', descKey: 'nav.desc.bulkImport' },
  ],
  BRANCH_ADMIN: [
    { to: '/branch', labelKey: 'nav.dashboard', shortKey: 'nav.home', icon: <HomeOutlined />, primary: true },
    { to: '/branch/approvals', labelKey: 'nav.approvals', icon: <CheckSquareOutlined />, primary: true },
    { to: '/branch/attendance', labelKey: 'nav.attendance', icon: <CalendarOutlined />, primary: true },
    { to: '/branch/renewals', labelKey: 'nav.renewals', icon: <ReloadOutlined />, primary: true },
    // People
    { to: '/branch/members', labelKey: 'nav.members', icon: <TeamOutlined />, group: 'people', descKey: 'nav.desc.members', groupStart: true },
    { to: '/branch/enquiries', labelKey: 'nav.enquiries', icon: <UserAddOutlined />, group: 'people', descKey: 'nav.desc.enquiries' },
    { to: '/branch/inactive-members', labelKey: 'nav.inactiveMembers', icon: <UserDeleteOutlined />, group: 'people', descKey: 'nav.desc.inactiveMembers' },
    { to: '/branch/import', labelKey: 'nav.bulkImport', icon: <UploadOutlined />, group: 'people', descKey: 'nav.desc.bulkImport' },
    { to: '/branch/delete-requests', labelKey: 'nav.deleteRequests', icon: <DeleteOutlined />, group: 'people', descKey: 'nav.desc.deleteRequests' },
    // Daily desk
    { to: '/branch/qr', labelKey: 'nav.qrPoster', icon: <QrcodeOutlined />, group: 'desk', descKey: 'nav.desc.qrPoster', groupStart: true },
    { to: '/branch/classes', labelKey: 'nav.classes', icon: <ScheduleOutlined />, group: 'desk', descKey: 'nav.desc.classes' },
    { to: '/branch/training', labelKey: 'nav.training', icon: <ThunderboltOutlined />, group: 'desk', descKey: 'nav.desc.training' },
    { to: '/branch/staff-attendance', labelKey: 'nav.staffAttendance', icon: <ClockCircleOutlined />, group: 'desk', descKey: 'nav.desc.staffAttendance' },
    { to: '/branch/pulsy', labelKey: 'nav.pulsy', icon: <CommentOutlined />, group: 'desk', descKey: 'nav.desc.pulsy' },
    // Grow
    { to: '/branch/whatsapp', labelKey: 'nav.whatsapp', icon: <WhatsAppOutlined />, group: 'grow', descKey: 'nav.desc.whatsapp', groupStart: true },
    { to: '/branch/referrals', labelKey: 'nav.referrals', icon: <GiftOutlined />, group: 'grow', descKey: 'nav.desc.referrals' },
    { to: '/branch/announcements', labelKey: 'nav.announcements', icon: <NotificationOutlined />, group: 'grow', descKey: 'nav.desc.announcements' },
    { to: '/branch/fit-plans', labelKey: 'nav.fitPlans', icon: <ProfileOutlined />, group: 'grow', descKey: 'nav.desc.fitPlans' },
  ],
};

/** The area home matches only itself; other items also match their sub-pages. */
export const isActive = (item: NavItem, pathname: string, home: string): boolean =>
  item.to === home ? pathname === home : pathname === item.to || pathname.startsWith(`${item.to}/`);
