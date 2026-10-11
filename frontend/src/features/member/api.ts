import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { http, type Schemas } from '../../api/http';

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
};

export const DEFAULT_GOALS: GoalsDto = { stepGoal: 8000, sleepGoalMinutes: 450, waterGoal: 8 };

export const useHome = () => useQuery({ queryKey: meKeys.home, queryFn: () => http.get<HomeDto>('/me/home') });
export const useProfile = () => useQuery({ queryKey: meKeys.profile, queryFn: () => http.get<MeProfileDto>('/me/profile') });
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
