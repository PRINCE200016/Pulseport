import { useQuery } from '@tanstack/react-query';
import { http, type Page } from '../../../api/http';
import type { BodyPart } from '../../workoutLog/api';

// Member weekly and monthly reports (D97) are newer than the generated API types
export type ReportPeriod = 'WEEK' | 'MONTH';
export type ReportSummary = {
  id: number;
  period: ReportPeriod;
  periodStart: string;
  periodEnd: string;
  source?: 'AI' | 'RULES';
  language?: string;
  createdAt?: string;
  visitDays?: number;
  workoutSessions?: number;
  xpEarned?: number;
};
export type ReportStats = {
  visitDays?: number;
  previousVisitDays?: number;
  longestVisitStreak?: number;
  restDays?: number;
  daysInPeriod?: number;
  steps?: { avg?: number | null; goal?: number; goalDays?: number; loggedDays?: number };
  sleep?: { avgMinutes?: number | null; goalMinutes?: number; loggedDays?: number };
  water?: { avgGlasses?: number | null; goal?: number; loggedDays?: number };
  weight?: { start?: number | null; end?: number | null; change?: number | null };
  mood?: { avg?: number | null; loggedDays?: number };
  workouts?: { sessions?: number; minutes?: number; avgEffort?: number | null; parts?: { bodyPart: BodyPart; sessions: number }[]; missed?: BodyPart[] };
  xp?: { earned?: number; levelStart?: number; levelEnd?: number };
};
export type Report = ReportSummary & { stats?: ReportStats; content?: { wentWell?: string; mistakes?: string; fixNext?: string; actions?: string[] } };
export type ReportSettings = { emailEnabled?: boolean };

export const reportKeys = {
  list: (period: string) => ['me', 'reports', 'list', period] as const,
  one: (id: string) => ['me', 'reports', 'one', id] as const,
  latest: ['me', 'reports', 'latest'] as const,
  settings: ['me', 'reports', 'settings'] as const,
};

export const useReports = (period: ReportPeriod | '') =>
  useQuery({ queryKey: reportKeys.list(period), queryFn: () => http.get<Page<ReportSummary>>('/me/reports', { period: period || undefined, size: 30 }) });
export const useReport = (id: string) => useQuery({ queryKey: reportKeys.one(id), queryFn: () => http.get<Report>(`/me/reports/${id}`) });
export const useLatestReport = () =>
  useQuery({ queryKey: reportKeys.latest, queryFn: async () => (await http.get<Page<ReportSummary>>('/me/reports', { size: 1 })).items?.[0] ?? null, staleTime: 10 * 60_000 });
export const useReportSettings = () => useQuery({ queryKey: reportKeys.settings, queryFn: () => http.get<ReportSettings>('/me/reports/settings') });

/** The newest report the member has seen, so the Today card shows each new one once. */
export const SEEN_KEY = 'pp-report-seen';
