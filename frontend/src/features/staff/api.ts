import { createContext, useContext } from 'react';
import { useQuery, type QueryClient } from '@tanstack/react-query';
import { http, type Page, type Schemas } from '../../api/http';

export type StaffAreaRole = 'GYM_OWNER' | 'BRANCH_ADMIN';

export type Dashboard = Schemas['ManageDashboardDto'];
export type PendingMember = Schemas['PendingMemberDto'];
export type MemberListItem = Schemas['MemberListItemDto'];
export type MemberDetail = Schemas['MemberDetailDto'];
export type Membership = Schemas['MembershipDto'];
export type MembershipPlan = Schemas['MembershipPlanDto'];
export type MemberHealth = Schemas['MemberHealthDto'];
export type ImportResult = Schemas['ImportResultDto'];
export type Branch = Schemas['BranchDto'];
export type InactiveMember = Schemas['InactiveMemberDto'];
export type Announcement = Schemas['AnnouncementDto'];
export type Visit = Schemas['AttendanceDto'];
export type TransferResult = Schemas['MemberTransferResultDto'];
export type DeletionRequest = Schemas['DeletionRequestDto'];
export type Enquiry = Schemas['EnquiryDto'];
export type AtRiskMember = Schemas['AtRiskMemberDto'];
export type EnquiryDetail = Schemas['EnquiryDetailDto'];
export type EnquiryNote = Schemas['EnquiryNoteDto'];
export type EnquirySummary = Schemas['EnquirySummaryDto'];

/**
 * Row of GET /manage/renewals-due (Design.md 13.2.6). shortcut: the OpenAPI file names this DTO and
 * the platform renewal row both "RenewalDueDto", so Schemas has only the platform shape; typed by
 * hand until the backend renames one of them.
 */
export interface MemberRenewalDue {
  memberId: number;
  memberCode?: string;
  fullName?: string;
  phone?: string;
  branchId?: number;
  branchName?: string;
  membershipId?: number;
  planName?: string;
  endDate?: string;
  daysLeft?: number;
}

/** The role whose area mounts these screens; it changes scope, columns and filters (Design.md 6.4). */
export const StaffRoleContext = createContext<StaffAreaRole>('BRANCH_ADMIN');

export const useStaff = () => {
  const role = useContext(StaffRoleContext);
  const isOwner = role === 'GYM_OWNER';
  return { role, isOwner, base: isOwner ? '/owner' : '/branch' };
};

export const staffKeys = {
  all: ['staff'] as const,
  dashboard: (branchId: string) => ['staff', 'dashboard', branchId] as const,
  approvals: (branchId: string) => ['staff', 'approvals', branchId] as const,
  members: (filters: Record<string, string>) => ['staff', 'members', filters] as const,
  member: (id: string) => ['staff', 'member', id] as const,
  memberships: (id: string) => ['staff', 'memberships', id] as const,
  renewSame: (id: number) => ['staff', 'renew-same', id] as const,
  health: (id: string, from: string, to: string) => ['staff', 'health', id, from, to] as const,
  renewals: (days: string, branchId: string) => ['staff', 'renewals', days, branchId] as const,
  plans: (branchId: number | undefined) => ['staff', 'plans', branchId ?? 'all'] as const,
  inactive: (days: string, branchId: string) => ['staff', 'inactive', days, branchId] as const,
  announcements: (branchId: string) => ['staff', 'announcements', branchId] as const,
  attendance: (date: string, branchId: string) => ['staff', 'attendance', date, branchId] as const,
  deletionRequests: (status: string, branchId: string) => ['staff', 'delete-requests', status, branchId] as const,
  enquiries: (view: string, branchId: string, q: string) => ['staff', 'enquiries', 'list', view, branchId, q] as const,
  enquirySummary: (branchId: string) => ['staff', 'enquiries', 'summary', branchId] as const,
  enquiry: (id: string) => ['staff', 'enquiries', 'detail', id] as const,
  atRisk: (days: string, branchId: string) => ['staff', 'at-risk', days, branchId] as const,
};

export const useDashboard = (branchId: string) =>
  useQuery({
    queryKey: staffKeys.dashboard(branchId),
    queryFn: () => http.get<Dashboard>('/manage/dashboard', { branchId }),
  });

/** Owner branch list for the scope selector and import picker (Design.md 8.3). */
export const useOwnerBranches = (enabled: boolean) =>
  useQuery({
    queryKey: ['owner', 'branches', 'scope'],
    queryFn: () => http.get<Page<Branch>>('/owner/branches', { size: 100, sort: 'name,asc' }),
    enabled,
    staleTime: 5 * 60_000,
  });

/** Active plans valid at the member's branch, for approve and renew. */
export const usePlans = (branchId: number | undefined, enabled = true) =>
  useQuery({
    queryKey: staffKeys.plans(branchId),
    queryFn: () => http.get<Page<MembershipPlan>>('/manage/membership-plans', { active: true, branchId, size: 100 }),
    enabled,
  });

export const useMember = (id: string) =>
  useQuery({ queryKey: staffKeys.member(id), queryFn: () => http.get<MemberDetail>(`/manage/members/${id}`) });

/** After any member or membership change: lists, counts and the shell's nav badges. */
export const invalidateStaff = (client: QueryClient) => {
  void client.invalidateQueries({ queryKey: staffKeys.all });
  void client.invalidateQueries({ queryKey: ['nav-counts'] });
};

/** "YYYY-MM-DD" plus n days, in local calendar terms. */
export const addDays = (iso: string, days: number) => {
  const [y, m, d] = iso.split('-').map(Number);
  const date = new Date(y!, m! - 1, d! + days);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
};

const utcDay = (iso: string) => {
  const [y, m, d] = iso.split('-').map(Number);
  return Date.UTC(y!, m! - 1, d!);
};

/**
 * Days left until paid-until, like the members list: the current membership's days left plus any
 * renewal queued after it (the membership's own daysLeft stops at its end date).
 */
export const paidDaysLeft = (daysLeft: number, endDate: string | undefined, paidUntil: string | undefined) =>
  daysLeft + (endDate && paidUntil && paidUntil > endDate ? Math.round((utcDay(paidUntil) - utcDay(endDate)) / 86_400_000) : 0);
