import { useQuery } from '@tanstack/react-query';
import { Capacitor } from '@capacitor/core';
import { http, type Schemas } from '../../api/http';
import { readFlag } from '../member/storage';

/**
 * The member app UI (v3) is for the Android app only; the website keeps the classic member screens.
 * `pp-app-ui=1` in localStorage shows it in a browser for development and screenshots.
 */
export const isAppUi = () => Capacitor.isNativePlatform() || readFlag('local', 'pp-app-ui') === '1';

/** GET /me/game (D87): level, XP, streak and the five stats, all derived from existing data. */
export type GameDto = Schemas['MemberGameDto'];
export type MemberPlan = Schemas['MemberPlanDto'];
export type WorkoutCompletion = Schemas['WorkoutCompletionDto'];

export const gameKeys = {
  game: ['me', 'game'] as const,
  plans: ['me', 'plans'] as const,
  completion: ['me', 'plans', 'completion'] as const,
};

export const useGame = () => useQuery({ queryKey: gameKeys.game, queryFn: () => http.get<GameDto>('/me/game') });
export const usePlans = () => useQuery({ queryKey: gameKeys.plans, queryFn: () => http.get<MemberPlan[]>('/me/plans') });
export const useCompletion = (enabled = true) =>
  useQuery({ queryKey: gameKeys.completion, queryFn: () => http.get<WorkoutCompletion>('/me/plans/workout/completion'), enabled });

/** The member's workout plan, if a coach gave one. */
export const workoutPlan = (plans?: MemberPlan[]) => plans?.find((p) => p.kind === 'WORKOUT' && (p.workout?.days?.length ?? 0) > 0);

/** XP the server gives per action (D87); shown next to each action. */
export const XP = { visit: 50, workout: 40, steps: 30, water: 20, sleep: 10, weight: 10, mood: 5 } as const;

/** Rank names by level band (en/hi keys under app.rank.*). */
const RANKS = ['rookie', 'bronze', 'iron', 'steel', 'silver', 'gold', 'platinum', 'titan'] as const;
export const rankKey = (level = 1) => `app.rank.${RANKS[Math.min(RANKS.length - 1, Math.floor((Math.max(level, 1) - 1) / 3))]}`;

/** Progress inside the current level, 0..1. */
export const levelProgress = (g?: GameDto) => {
  if (!g?.nextLevelXp || g.xp == null) return 0;
  const start = g.levelStartXp ?? 0;
  return Math.min(1, Math.max(0, (g.xp - start) / Math.max(1, g.nextLevelXp - start)));
};

/** A local "YYYY-MM-DD" a number of days from an ISO date. */
export const addDays = (iso: string, days: number) => {
  const [y, m, d] = iso.split('-').map(Number) as [number, number, number];
  const date = new Date(y, m - 1, d + days);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
};
