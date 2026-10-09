package com.pulseport.security;

/**
 * User roles used as JWT claims and for method-level security checks.
 * Values must match the {@code role} column values in the {@code users} table.
 */
public enum Role {
    PLATFORM_ADMIN,
    GYM_OWNER,
    BRANCH_ADMIN,
    MEMBER
}
