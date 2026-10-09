package com.pulseport.security;

public final class TenantContext {

    private static final ThreadLocal<TenantData> CURRENT_TENANT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(Long userId, String role, Long gymId, Long branchId) {
        CURRENT_TENANT.set(new TenantData(userId, role, gymId, branchId));
    }

    public static void set(TenantData data) {
        CURRENT_TENANT.set(data);
    }

    public static TenantData get() {
        return CURRENT_TENANT.get();
    }

    public static Long getUserId() {
        TenantData data = CURRENT_TENANT.get();
        return data != null ? data.userId() : null;
    }

    public static String getRole() {
        TenantData data = CURRENT_TENANT.get();
        return data != null ? data.role() : null;
    }

    public static Long getGymId() {
        TenantData data = CURRENT_TENANT.get();
        return data != null ? data.gymId() : null;
    }

    public static Long getBranchId() {
        TenantData data = CURRENT_TENANT.get();
        return data != null ? data.branchId() : null;
    }

    public static void clear() {
        CURRENT_TENANT.remove();
    }

    public record TenantData(Long userId, String role, Long gymId, Long branchId) {
    }
}
