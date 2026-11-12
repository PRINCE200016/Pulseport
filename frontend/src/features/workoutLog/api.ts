import { useQuery } from '@tanstack/react-query';
import { http } from '../../api/http';

// Post-workout quick log (D91, D92 backend; D94 screens) is newer than the generated API types
export const BODY_PARTS = ['CHEST', 'BACK', 'SHOULDERS', 'ARMS', 'LEGS', 'CORE', 'CARDIO', 'FLEXIBILITY'] as const;
export type BodyPart = (typeof BODY_PARTS)[number];
export const PART_ICON: Record<BodyPart, string> = {
  CHEST: '🏋️',
  BACK: '🧗',
  SHOULDERS: '🤸',
  ARMS: '💪',
  LEGS: '🦵',
  CORE: '🎯',
  CARDIO: '🏃',
  FLEXIBILITY: '🧘',
};

export type ExerciseDto = { id: number; name: string; nameHi?: string | null; bodyPart: BodyPart; secondaryPart?: BodyPart | null };
export type ExerciseEntry = { exerciseId: number; sets?: number | null; reps?: number | null; weightKg?: number | null };
export type WorkoutSuggest = {
  date: string;
  alreadyLogged?: number | null;
  durationMinutes?: number | null;
  suggestedParts?: BodyPart[];
  suggestedFrom?: 'PLAN' | 'LAST_WEEK' | null;
  planExercises?: { exerciseId?: number | null; name: string; sets?: number | null; reps?: string | null }[];
  lastByExercise?: { exerciseId: number; sets?: number | null; reps?: number | null; weightKg?: number | null; date: string }[];
};
export type BalancePart = { bodyPart: BodyPart; sessions: number; minutes: number; lastDate?: string | null; daysSince?: number | null; sharePercent: number };
export type WorkoutBalance = {
  days: number;
  from?: string;
  to?: string;
  sessions: number;
  minutes: number;
  minSessionsMet: boolean;
  lastLoggedDate?: string | null;
  parts: BalancePart[];
  missed?: BodyPart[] | null;
  focus?: { bodyPart: BodyPart; reason: 'MISSED' | 'LEGS_BEHIND' | 'LEAST_TRAINED' } | null;
  suggestionKey?: string;
};
/** POST /me/workouts (D91): only date and duration are required. */
export type QuickLogRequest = {
  date: string;
  durationMinutes: number;
  bodyParts?: BodyPart[];
  effort?: number;
  exercises?: ExerciseEntry[];
  planDone?: boolean;
};

export const workoutKeys = {
  suggest: (date: string) => ['me', 'workouts', 'suggest', date] as const,
  exercises: (part: string) => ['me', 'exercises', part] as const,
  balance: (days: number) => ['me', 'workouts', 'balance', days] as const,
  staffBalance: (memberId: string | number, days: number) => ['staff', 'member', memberId, 'workout-balance', days] as const,
};

export const useSuggest = (date: string, enabled = true) =>
  useQuery({ queryKey: workoutKeys.suggest(date), queryFn: () => http.get<WorkoutSuggest>('/me/workouts/suggest', { date }), enabled, staleTime: 60_000 });
export const useExercises = (part: BodyPart | null) =>
  useQuery({
    queryKey: workoutKeys.exercises(part ?? 'ALL'),
    queryFn: () => http.get<ExerciseDto[]>('/me/exercises', part ? { bodyPart: part } : undefined),
    enabled: !!part,
    staleTime: 60 * 60_000,
  });
export const useBalance = (days: 7 | 30, enabled = true) =>
  useQuery({ queryKey: workoutKeys.balance(days), queryFn: () => http.get<WorkoutBalance>('/me/workouts/balance', { days }), enabled });

/** An unsent quick log is kept on the phone and sent again when the network is back. */
const DRAFTS_KEY = 'pp-workout-drafts';
export const readDrafts = (): QuickLogRequest[] => {
  try {
    const list = JSON.parse(localStorage.getItem(DRAFTS_KEY) ?? '[]') as QuickLogRequest[];
    return Array.isArray(list) ? list : [];
  } catch {
    return [];
  }
};
export const writeDrafts = (list: QuickLogRequest[]) => {
  try {
    if (list.length) localStorage.setItem(DRAFTS_KEY, JSON.stringify(list));
    else localStorage.removeItem(DRAFTS_KEY);
  } catch {
    // storage unavailable: the draft lives only while the screen is open
  }
};
