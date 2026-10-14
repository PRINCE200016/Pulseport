import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { http, type Page, type Schemas } from '../../api/http';

/**
 * shortcut: docs/openapi.json maps HomeDto.membership to the unrelated "Membership" schema (two
 * backend records share the name), so the documented shape (Design.md 13.2.8) is typed here.
 * Use Schemas['HomeDto'] directly once the backend gives the nested record a unique schema name.
 */
export interface HomeMembership {
  state?: 'ACTIVE' | 'EXPIRING' | 'EXPIRED';
  paidUntil?: string;
  daysLeft?: number;
  planName?: string;
  alert?: boolean;
}
export type HomeDto = Omit<Schemas['HomeDto'], 'membership'> & { membership?: HomeMembership | null };
export type GoalsDto = Schemas['GoalsDto'];
export type MeProfileDto = Schemas['MeProfileDto'];
export type DayLogDto = Schemas['DayLogDto'];
export type WorkoutDto = Schemas['WorkoutDto'];
export type WorkoutTypeDto = Schemas['WorkoutTypeDto'];
export type WeightDto = Schemas['WeightDto'];
export type ProgressDto = Schemas['ProgressDto'];
export type MyMembershipDto = Schemas['MyMembershipDto'];
export type MembershipDto = Schemas['MembershipDto'];
export type MySettingsRequest = Schemas['MySettingsRequest'];
export type BadgesDto = Schemas['BadgesDto'];
export type BadgeCode = NonNullable<Schemas['EarnedBadge']['code']>;
export type WeeklySummaryDto = Schemas['WeeklySummaryDto'];
export type AnnouncementDto = Schemas['AnnouncementDto'];
export type AttendanceDto = Schemas['AttendanceDto'];
export interface MyAttendance {
  attendanceEnabled?: boolean;
  visits?: Page<AttendanceDto>;
}
export type WeeklyRecapDto = Schemas['WeeklyRecapDto'];
export type BuddyUsageDto = Schemas['BuddyUsageDto'];
export type BuddyChatResponse = Schemas['BuddyChatResponse'];
export type BuddyLogProposal = Schemas['BuddyLogProposal'];
export type BuddyMessageDto = Schemas['BuddyMessageDto'];

/** Every member query lives under ['me', ...] so a write can refresh the area at once. */
export const meKeys = {
  all: ['me'] as const,
  home: ['me', 'home'] as const,
  profile: ['me', 'profile'] as const,
  goals: ['me', 'goals'] as const,
  membership: ['me', 'membership'] as const,
  day: (date: string) => ['me', 'day', date] as const,
  workoutTypes: ['me', 'workout-types'] as const,
  weights: ['me', 'weights'] as const,
  progress: (range: string) => ['me', 'progress', range] as const,
  badges: ['me', 'badges'] as const,
  weekly: (week: string) => ['me', 'weekly-summary', week] as const,
  weeklyRecap: ['me', 'weekly-recap'] as const,
  buddyUsage: ['me', 'buddy', 'usage'] as const,
  buddyMessages: ['me', 'buddy', 'messages'] as const,
  announcements: ['me', 'announcements'] as const,
  attendance: (page: number) => ['me', 'attendance', page] as const,
  deleteRequest: ['me', 'delete-request'] as const,
};

export type MyDeletionRequestDto = Schemas['MyDeletionRequestDto'];

/**
 * The member's latest account deletion request, or null if they never asked (13.2.19). The envelope
 * leaves out a null `data`, and a query may not resolve to undefined, so the absence becomes null.
 */
export const useMyDeleteRequest = () =>
  useQuery({
    queryKey: meKeys.deleteRequest,
    queryFn: async () => (await http.get<MyDeletionRequestDto | undefined>('/me/delete-request')) ?? null,
  });

/** Buddy name from the member profile; the backend default is Pulsy. */
export const buddyNameOf = (profile?: MeProfileDto) => profile?.buddyName?.trim() || 'Pulsy';

export const DEFAULT_GOALS: GoalsDto = { stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 };

export const useHome = () => useQuery({ queryKey: meKeys.home, queryFn: () => http.get<HomeDto>('/me/home') });
export const useProfile = () => useQuery({ queryKey: meKeys.profile, queryFn: () => http.get<MeProfileDto>('/me/profile') });
// staleTime 0: a save on Log can award a badge
export const useBadges = () => useQuery({ queryKey: meKeys.badges, queryFn: () => http.get<BadgesDto>('/me/badges'), staleTime: 0 });
/** Never errors: plan flag, consent and today's count decide which Buddy screen shows. */
export const useBuddyUsage = () => useQuery({ queryKey: meKeys.buddyUsage, queryFn: () => http.get<BuddyUsageDto>('/me/buddy/usage') });
export const useGoals = () => useQuery({ queryKey: meKeys.goals, queryFn: () => http.get<GoalsDto>('/me/goals') });

/** PUT /me/settings: only the fields sent change; the answer is the new profile. */
export const useSaveSettings = () => {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body: MySettingsRequest) => http.put<MeProfileDto>('/me/settings', body),
    onSuccess: (profile) => {
      client.setQueryData(meKeys.profile, profile);
      void client.invalidateQueries({ queryKey: meKeys.home });
    },
  });
};

export const useAnnouncements = () =>
  useQuery({ queryKey: meKeys.announcements, queryFn: () => http.get<Page<AnnouncementDto>>('/me/announcements', { size: 50 }) });
/** Visits, newest first, plus the branch flag; attendance stays hidden while the flag is off and nothing was recorded. */
export const useMyAttendance = (page = 0) =>
  useQuery({ queryKey: meKeys.attendance(page), queryFn: () => http.get<MyAttendance>('/me/attendance', { page, size: 20 }) });
export const showsAttendance = (data: MyAttendance | undefined) => !!data && (!!data.attendanceEnabled || !!data.visits?.totalItems);
