import { http, type Page, type Schemas } from '../../api/http';

export type Branch = Schemas['BranchDto'];
// staffCode / temporaryPassword (D80) are newer than the generated API types
export type BranchAdmin = Schemas['BranchAdminDto'] & { staffCode?: string | null; temporaryPassword?: string | null };
export type MembershipPlan = Schemas['MembershipPlanDto'];
export type GymProfile = Schemas['GymProfileDto'];
export type Period = Schemas['Period'];

/**
 * The generated `Usage` schema is the Platform gym-detail record (activeBranches...): two backend
 * records share the name, so OpenAPI kept one. This is the owner one (OwnerSubscriptionDto.Usage).
 */
export interface OwnerUsage {
  branchesUsed: number;
  branchesMax: number | null;
  membersUsed: number;
  membersMax: number | null;
}
export type OwnerSubscription = Omit<Schemas['OwnerSubscriptionDto'], 'usage'> & { usage?: OwnerUsage };

export const ownerKeys = {
  branches: ['owner', 'branches'] as const,
  branch: (id: string | number) => ['owner', 'branches', 'detail', String(id)] as const,
  activeBranches: ['owner', 'branches', 'active'] as const,
  admins: ['owner', 'branch-admins'] as const,
  admin: (id: string | number) => ['owner', 'branch-admins', 'detail', String(id)] as const,
  plans: ['owner', 'plans'] as const,
  gym: ['owner', 'gym'] as const,
  subscription: ['owner', 'subscription'] as const,
};

type Query = Record<string, string | number | boolean | undefined | null>;

export const ownerApi = {
  branches: (params: Query) => http.get<Page<Branch>>('/owner/branches', params),
  // shortcut: one page of 100 for pickers; a gym with more than 100 branches would need paging
  activeBranches: () => http.get<Page<Branch>>('/owner/branches', { status: 'ACTIVE', size: 100, sort: 'name,asc' }),
  allBranches: () => http.get<Page<Branch>>('/owner/branches', { size: 100, sort: 'name,asc' }),
  branch: (id: string) => http.get<Branch>(`/owner/branches/${id}`),
  createBranch: (body: Schemas['BranchRequest']) => http.post<Branch>('/owner/branches', body),
  updateBranch: (id: string, body: Schemas['BranchRequest']) => http.put<Branch>(`/owner/branches/${id}`, body),
  branchStatus: (id: string, body: Schemas['BranchStatusRequest']) => http.patch<Branch>(`/owner/branches/${id}/status`, body),
  branchSettings: (id: string, body: Schemas['BranchSettingsRequest']) => http.patch<Branch>(`/owner/branches/${id}/settings`, body),

  admins: (params: Query) => http.get<Page<BranchAdmin>>('/owner/branch-admins', params),
  admin: (id: string) => http.get<BranchAdmin>(`/owner/branch-admins/${id}`),
  createAdmin: (body: Schemas['CreateBranchAdminRequest']) => http.post<BranchAdmin>('/owner/branch-admins', body),
  updateAdmin: (id: string, body: Schemas['UpdateBranchAdminRequest']) => http.put<BranchAdmin>(`/owner/branch-admins/${id}`, body),
  adminStatus: (id: string, body: Schemas['BranchAdminStatusRequest']) => http.patch<BranchAdmin>(`/owner/branch-admins/${id}/status`, body),
  resetAdminPassword: (id: string) => http.post<BranchAdmin>(`/owner/branch-admins/${id}/reset-password`),

  plans: (params: Query) => http.get<Page<MembershipPlan>>('/owner/membership-plans', params),
  /** There is no GET /owner/membership-plans/{id}: walk the list until the plan is found. */
  plan: async (id: string) => {
    for (let page = 0; ; page++) {
      const result = await ownerApi.plans({ page, size: 100, sort: 'id,asc' });
      const found = result.items.find((p) => String(p.id) === id);
      if (found) return found;
      if (page + 1 >= result.totalPages) throw Object.assign(new Error('not found'), { response: { status: 404, data: { errorCode: 'NOT_FOUND' } } });
    }
  },
  createPlan: (body: Schemas['CreateMembershipPlanRequest']) => http.post<MembershipPlan>('/owner/membership-plans', body),
  updatePlan: (id: string, body: Schemas['UpdateMembershipPlanRequest']) => http.put<MembershipPlan>(`/owner/membership-plans/${id}`, body),
  planStatus: (id: string, body: Schemas['MembershipPlanStatusRequest']) =>
    http.patch<MembershipPlan>(`/owner/membership-plans/${id}/status`, body),

  gym: () => http.get<GymProfile>('/owner/gym'),
  updateGym: (body: Schemas['UpdateGymProfileRequest']) => http.put<GymProfile>('/owner/gym', body),
  subscription: () => http.get<OwnerSubscription>('/owner/subscription'),
};

/** Blank optional text goes to the API as undefined (the backend turns blank into null anyway). */
export const optional = (value: string | undefined | null) => (value && value.trim() ? value.trim() : undefined);
