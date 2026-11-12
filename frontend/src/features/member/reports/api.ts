import { useQuery } from '@tanstack/react-query';
import { http, type Page, type Schemas } from '../../../api/http';

/** Member weekly and monthly reports (D97). */
export type ReportSummary = Schemas['MemberReportSummaryDto'];
export type ReportPeriod = NonNullable<ReportSummary['period']>;
export type Report = Schemas['MemberReportDto'];
export type ReportSettings = Schemas['MemberReportSettingsDto'];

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
