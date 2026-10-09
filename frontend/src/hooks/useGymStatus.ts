import { useAuthStore } from '../store/authStore';

export const useGymStatus = () => {
  const { gymStatus } = useAuthStore();

  return {
    gymStatus,
    isGrace: gymStatus === 'GRACE',
    isBlocked: gymStatus === 'BLOCKED',
    isOnHold: gymStatus === 'ON_HOLD',
    isPendingDeletion: gymStatus === 'DELETION_SCHEDULED',
    isActive: gymStatus === 'ACTIVE',
  };
};
