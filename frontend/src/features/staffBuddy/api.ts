import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { http, type Page, type Schemas } from '../../api/http';
import i18n from '../../i18n/i18n';
import type { UserRole } from '../../store/authStore';

export type StaffReply = Schemas['StaffBuddyReply'];
export type StaffBrief = Schemas['StaffBuddyBrief'];
export type StaffUsage = Schemas['StaffBuddyUsage'];
export type StaffMessage = Schemas['StaffBuddyMessage'];
export type StaffAction = NonNullable<Schemas['StaffBuddyActionItem']['action']>;
export type StaffActionItem = Schemas['StaffBuddyActionItem'];
export type StaffDraft = Schemas['StaffBuddyDraft'];
export type StaffIntent = NonNullable<Schemas['StaffBuddyChatRequest']['intent']>;

/** Staff Pulsy queries live under ['staff-buddy', ...] (M6.5, D38). */
export const pulsyKeys = {
  all: ['staff-buddy'] as const,
  brief: (branchId?: string, lang?: string) => ['staff-buddy', 'brief', branchId ?? '', lang ?? ''] as const,
  usage: ['staff-buddy', 'usage'] as const,
  messages: ['staff-buddy', 'messages'] as const,
};

/** The reply language follows the UI: Hindi UI gets Hindi, everything else English. */
export const pulsyLanguage = () => (i18n.resolvedLanguage === 'hi' ? 'HINDI' : 'ENGLISH');

export const useStaffBrief = (branchId?: string) => {
  const language = pulsyLanguage();
  return useQuery({
    queryKey: pulsyKeys.brief(branchId, language),
    queryFn: () => http.get<StaffBrief>('/staff-buddy/brief', { branchId: branchId || undefined, language }),
  });
};

/** Never errors: plan flag, consent and today's count decide what the page shows. */
export const useStaffUsage = () => useQuery({ queryKey: pulsyKeys.usage, queryFn: () => http.get<StaffUsage>('/staff-buddy/usage') });

/** The latest 50 messages, newest first (the page shows them oldest first). */
export const useStaffMessages = () =>
  useQuery({ queryKey: pulsyKeys.messages, queryFn: () => http.get<Page<StaffMessage>>('/staff-buddy/messages', { size: 50 }) });

export const useStaffChat = () => {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (body: { message?: string; intent?: StaffIntent; branchId?: number }) =>
      http.post<StaffReply>('/staff-buddy/chat', { ...body, language: pulsyLanguage() }),
    onSettled: () => {
      void client.invalidateQueries({ queryKey: pulsyKeys.messages });
      void client.invalidateQueries({ queryKey: pulsyKeys.usage });
    },
  });
};

export const useStaffConsent = () => {
  const client = useQueryClient();
  return useMutation({
    mutationFn: (consent: boolean) => http.put<StaffUsage>('/staff-buddy/consent', { consent }),
    onSuccess: (usage) => client.setQueryData(pulsyKeys.usage, usage),
  });
};

export const useClearStaffChat = () => {
  const client = useQueryClient();
  return useMutation({
    mutationFn: () => http.delete('/staff-buddy/messages'),
    onSuccess: () => void client.invalidateQueries({ queryKey: pulsyKeys.messages }),
  });
};

type StaffRole = Exclude<UserRole, 'MEMBER'>;

/** Where each Pulsy action button goes, per role (the backend only sends actions the role may open). */
export const actionRoute = (action: StaffAction, role: StaffRole): string => {
  const base = role === 'GYM_OWNER' ? '/owner' : '/branch';
  switch (action) {
    case 'GYM_REQUESTS': return '/platform/gym-requests';
    case 'PLATFORM_RENEWALS': return '/platform/renewals?days=15';
    case 'GRACE_GYMS': return '/platform/gyms?status=GRACE';
    case 'BLOCKED_GYMS': return '/platform/gyms?status=BLOCKED';
    case 'INACTIVE_GYMS': return '/platform';
    case 'AI_USAGE': return '/platform/ai-usage';
    case 'APPROVALS': return `${base}/approvals`;
    case 'RENEWALS': return `${base}/renewals`;
    case 'INACTIVE_MEMBERS': return `${base}/inactive-members`;
    case 'MEMBERS': return `${base}/members`;
    case 'NEW_ANNOUNCEMENT': return `${base}/announcements/new`;
    case 'ATTENDANCE': return `${base}/attendance`;
    case 'REPORTS': return '/owner/reports';
    case 'BRANCHES': return '/owner/branches';
    case 'TRANSFERS': return '/owner/transfers';
  }
};

/** The quick questions each role can ask (the backend refuses the others). */
export const INTENTS: Record<StaffRole, StaffIntent[]> = {
  PLATFORM_ADMIN: ['TODAY', 'GYMS_ATTENTION', 'REVENUE'],
  GYM_OWNER: ['TODAY', 'BRANCHES', 'CALL_LIST'],
  BRANCH_ADMIN: ['TODAY', 'CALL_LIST'],
};
