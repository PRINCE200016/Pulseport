import { useQuery } from '@tanstack/react-query';
import { http, type Schemas } from '../../api/http';

/** Post-workout quick log (D91, D92 backend; D94-D95 screens). */
export const BODY_PARTS = ['CHEST', 'BACK', 'SHOULDERS', 'ARMS', 'LEGS', 'CORE', 'CARDIO', 'FLEXIBILITY'] as const;
export type BodyPart = NonNullable<Schemas['ExerciseDto']['bodyPart']>;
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

export type ExerciseDto = Schemas['ExerciseDto'];
export type WorkoutSuggest = Schemas['WorkoutSuggestDto'];
export type WorkoutBalance = Schemas['WorkoutBalanceDto'];
/** POST /me/workouts (D91): only date and duration are required. */
export type QuickLogRequest = Schemas['WorkoutRequest'];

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
