package com.pulseport.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.pulseport.auth.UserRepository;
import com.pulseport.gym.BranchRepository;
import com.pulseport.gym.BranchStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.Optional;

/**
 * Current account and branch state for {@link SubscriptionGuardFilter}, so that disabling a user,
 * moving a Branch Admin to another branch, resetting a password or deactivating a branch takes
 * effect on the next request instead of when the 15-minute access token expires.
 *
 * <p>Any service that changes a user's status, branch or must_change_password flag must call
 * {@link #evictUser(Long)}; any service that changes a branch's status must call
 * {@link #evictBranch(Long)}. Entries also expire after 5 minutes as a safety net. In memory,
 * which is correct for the single instance (D25).</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AccountStateCache {

    /** The parts of a user row that decide whether an existing access token is still usable. */
    public record AccountState(String status, Long branchId, boolean mustChangePassword) {}

    private final UserRepository userRepository;
    private final BranchRepository branchRepository;

    private final Cache<Long, Optional<AccountState>> users = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(5))
            .maximumSize(50_000)
            .build();
    private final Cache<Long, Optional<BranchStatus>> branches = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(5))
            .maximumSize(10_000)
            .build();

    /** Empty if the user no longer exists. find() is not affected by the Hibernate tenant filters. */
    public Optional<AccountState> user(Long userId) {
        return users.get(userId, id -> userRepository.findById(id)
                .map(u -> new AccountState(u.getStatus(), u.getBranchId(), Boolean.TRUE.equals(u.getMustChangePassword()))));
    }

    /** Empty if the branch no longer exists. */
    public Optional<BranchStatus> branchStatus(Long branchId) {
        return branches.get(branchId, id -> branchRepository.findById(id).map(b -> b.getStatus()));
    }

    /**
     * Evicts after the surrounding transaction commits (immediately if there is none), so a
     * concurrent request cannot re-cache the old row between the eviction and the commit.
     */
    public void evictUser(Long userId) {
        if (userId != null) {
            afterCommit(() -> {
                log.debug("Evicting account state for userId: {}", userId);
                users.invalidate(userId);
            });
        }
    }

    /** Evicts after commit, like {@link #evictUser(Long)}. */
    public void evictBranch(Long branchId) {
        if (branchId != null) {
            afterCommit(() -> {
                log.debug("Evicting branch status for branchId: {}", branchId);
                branches.invalidate(branchId);
            });
        }
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    /** Clears everything. Used by tests that share one application context. */
    public void clear() {
        users.invalidateAll();
        branches.invalidateAll();
    }
}
