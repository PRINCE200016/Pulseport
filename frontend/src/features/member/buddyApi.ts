import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { http, type Schemas } from '../../api/http';
import { meKeys, type DayLogDto } from './api';

export type BuddyChatResponse = Schemas['BuddyChatResponse'];
export type BuddyProposal = Schemas['BuddyProposalDto'];
export type BuddyUsage = Schemas['BuddyUsageDto'];
export type BuddyMessage = Schemas['BuddyMessageDto'];
export type BuddyMessages = Schemas['BuddyMessagesDto'];

export const buddyKeys = {
  usage: ['me', 'buddy', 'usage'] as const,
  messages: ['me', 'buddy', 'messages'] as const,
};

export const useBuddyUsage = () =>
  useQuery({ queryKey: buddyKeys.usage, queryFn: () => http.get<BuddyUsage>('/me/buddy/usage') });

/** History pages, newest page first; each page is oldest first (cursor = nextBefore). */
export const useBuddyMessages = (enabled: boolean) =>
  useInfiniteQuery({
    queryKey: buddyKeys.messages,
    enabled,
    initialPageParam: undefined as number | undefined,
    queryFn: ({ pageParam }) => http.get<BuddyMessages>('/me/buddy/messages', { before: pageParam, size: 30 }),
    getNextPageParam: (last) => last.nextBefore ?? undefined,
  });

export const useSendChat = () =>
  useMutation({ mutationFn: (message: string) => http.post<BuddyChatResponse>('/me/buddy/chat', { message }) });

export const useClearChat = () => {
  const client = useQueryClient();
  return useMutation({
    mutationFn: () => http.delete('/me/buddy/messages'),
    onSuccess: () => client.removeQueries({ queryKey: buddyKeys.messages }),
  });
};

/** Log value ranges, the same as the log endpoints (a value outside cannot be saved). */
export const PROPOSAL_RANGES = {
  steps: [0, 100000],
  sleepMinutes: [1, 1440],
  waterGlasses: [0, 30],
  minutes: [1, 600],
} as const;

export const inRange = (key: keyof typeof PROPOSAL_RANGES, value: number | null | undefined) =>
  value == null || (Number.isInteger(value) && value >= PROPOSAL_RANGES[key][0] && value <= PROPOSAL_RANGES[key][1]);

/**
 * Saves a confirmed proposal through the normal log endpoints (spec 9.9): the daily values are
 * merged into the day as it is (PUT replaces the whole day), then each workout is added. Returns the
 * buddy's reaction to the last save.
 */
export const saveProposal = async (p: BuddyProposal): Promise<string | undefined> => {
  const date = p.date as string;
  let reaction: string | undefined;
  if (p.steps != null || p.sleepMinutes != null || p.waterGlasses != null) {
    const day = await http.get<DayLogDto>('/me/logs/daily', { date });
    const keepTimes = p.sleepMinutes == null && day.sleepStart && day.sleepEnd;
    const saved = await http.put<DayLogDto>(`/me/logs/daily/${date}`, {
      steps: p.steps ?? day.steps ?? null,
      waterGlasses: p.waterGlasses ?? day.waterGlasses ?? null,
      ...(keepTimes
        ? { sleepStart: day.sleepStart, sleepEnd: day.sleepEnd }
        : { sleepMinutes: p.sleepMinutes ?? day.sleepMinutes ?? null }),
    });
    reaction = saved.buddyReaction ?? undefined;
  }
  for (const w of p.workouts ?? []) {
    const saved = await http.post<Schemas['WorkoutDto']>('/me/workouts', { date, workoutTypeId: w.workoutTypeId, durationMinutes: w.minutes });
    reaction = saved.buddyReaction ?? reaction;
  }
  return reaction;
};

/** After a proposal save, everything that shows logs is stale (the chat itself is not). */
export const useInvalidateLogs = () => {
  const client = useQueryClient();
  return () => void client.invalidateQueries({ queryKey: meKeys.all, predicate: (q) => q.queryKey[1] !== 'buddy' });
};
