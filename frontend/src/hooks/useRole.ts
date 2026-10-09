import { useAuthStore } from '../store/authStore';

export const useRole = () => {
  const { user } = useAuthStore();
  const role = user?.role;

  return {
    role,
    isPlatformAdmin: role === 'PLATFORM_ADMIN',
    isGymOwner: role === 'GYM_OWNER',
    isBranchAdmin: role === 'BRANCH_ADMIN',
    isMember: role === 'MEMBER',
  };
};
