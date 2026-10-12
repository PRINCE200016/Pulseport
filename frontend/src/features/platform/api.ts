import type { QueryClient } from '@tanstack/react-query';
import { http, type Page, type Schemas } from '../../api/http';
import { toApiError } from '../../api/errors';
import { toast } from '../../app/navigation';
import i18n from '../../i18n/i18n';

export type Dashboard = Schemas['PlatformDashboardDto'];
export type GymListItem = Schemas['GymListItemDto'];
export type GymDetail = Schemas['GymDetailDto'];
export type GymStatus = NonNullable<GymDetail['status']>;
export type GymSubscription = Schemas['GymSubscriptionDto'];
export type RenewalDue = Schemas['RenewalDueDto'];
export type Plan = Schemas['SubscriptionPlanDto'];
export type WorkoutType = Schemas['WorkoutTypeDto'];
export type AuditEntry = Schemas['AuditLogDto'];
export type Settings = Schemas['PlatformSettingsDto'];
export type BuddyTemplate = Schemas['BuddyTemplateDto'];
export type AiUsageReport = Schemas['AiUsageReportDto'];
export type AiUsageDay = Schemas['AiUsageDay'];
export type AiUsageGym = Schemas['AiUsageGym'];

/** Every platform query lives under ['platform', ...] so one invalidation refreshes the area. */
export const keys = {
  dashboard: ['platform', 'dashboard'],
  gyms: ['platform', 'gyms'],
  gym: (id: string | number) => ['platform', 'gym', String(id)],
  subscriptions: (id: string | number) => ['platform', 'gym', String(id), 'subscriptions'],
  renewals: ['platform', 'renewals'],
  plans: ['platform', 'plans'],
  workoutTypes: ['platform', 'workout-types'],
  audit: ['platform', 'audit'],
  settings: ['platform', 'settings'],
  buddyTemplates: ['platform', 'buddy-templates'],
  aiUsage: ['platform', 'ai-usage'],
} as const;

export const api = {
  dashboard: () => http.get<Dashboard>('/platform/dashboard'),
  gyms: (params: Record<string, string | number | undefined>) => http.get<Page<GymListItem>>('/platform/gyms', params),
  gym: (id: string) => http.get<GymDetail>(`/platform/gyms/${id}`),
  subscriptions: (id: string, page: number) => http.get<Page<GymSubscription>>(`/platform/gyms/${id}/subscriptions`, { page }),
  renewals: (days: number, page: number, size?: number) => http.get<Page<RenewalDue>>('/platform/renewals-due', { days, page, size }),
  // shortcut: a single page of 100 plans feeds pickers and the edit sheet (no GET by id); page it if plans ever exceed 100
  plans: (active?: boolean) => http.get<Page<Plan>>('/platform/subscription-plans', { active, size: 100, sort: 'name,asc' }),
  workoutTypes: () => http.get<WorkoutType[]>('/platform/workout-types'),
  audit: (params: Record<string, string | number | undefined>) => http.get<Page<AuditEntry>>('/platform/audit-logs', params),
  settings: () => http.get<Settings>('/platform/settings'),
  buddyTemplates: (params: { category?: string; language?: string }) => http.get<BuddyTemplate[]>('/platform/buddy-templates', params),
  aiUsage: (from: string, to: string) => http.get<AiUsageReport>('/platform/ai-usage', { from, to }),
};

/** After a mutation: refresh the platform area and the nav badges. */
export const invalidatePlatform = (client: QueryClient) => {
  void client.invalidateQueries({ queryKey: ['platform'] });
  void client.invalidateQueries({ queryKey: ['nav-counts'] });
};

/**
 * Action errors without a form (Design.md 9): INVALID_STATUS_TRANSITION shows the API message and
 * refreshes the record; NOT_FOUND uses the screen's message; anything else shows the API message.
 */
export const handleActionError = (error: unknown, client: QueryClient, notFound?: string) => {
  const apiError = toApiError(error);
  if (apiError.code === 'OFFLINE') return apiError;
  if (apiError.code === 'INVALID_STATUS_TRANSITION') invalidatePlatform(client);
  const text = apiError.code === 'NOT_FOUND' && notFound ? notFound : apiError.message ?? i18n.t('errors.generic');
  toast.error(text);
  return apiError;
};

/** D11: MONTHLY = start + 1 month - 1 day; YEARLY = start + 1 year - 1 day. Returns "YYYY-MM-DD". */
export const periodEnd = (start: string, cycle: 'MONTHLY' | 'YEARLY') => {
  const [y, m, d] = start.split('-').map(Number) as [number, number, number];
  const months = cycle === 'MONTHLY' ? 1 : 12;
  // Clamp to the last day of the target month (31 Jan + 1 month = 28/29 Feb), then step back a day.
  const target = new Date(y, m - 1 + months, 1);
  const lastDay = new Date(target.getFullYear(), target.getMonth() + 1, 0).getDate();
  const end = new Date(target.getFullYear(), target.getMonth(), Math.min(d, lastDay) - 1);
  return `${end.getFullYear()}-${String(end.getMonth() + 1).padStart(2, '0')}-${String(end.getDate()).padStart(2, '0')}`;
};

/** Gym statuses each Danger-zone action is allowed from (Design.md 7.3, 13.2.4). */
export const DANGER_ACTIONS = {
  hold: ['ACTIVE', 'GRACE'],
  block: ['ACTIVE', 'GRACE', 'ON_HOLD'],
  activate: ['GRACE', 'ON_HOLD', 'BLOCKED'],
} as const satisfies Record<string, readonly GymStatus[]>;

export const RENEWABLE: readonly GymStatus[] = ['ACTIVE', 'GRACE', 'ON_HOLD', 'BLOCKED'];
