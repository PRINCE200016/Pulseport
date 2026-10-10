package com.pulseport.support;

import com.pulseport.auth.User;
import com.pulseport.gym.Branch;
import com.pulseport.gym.Gym;

import java.util.List;
import java.util.stream.Stream;

/**
 * Shared test data (master plan 10.3): two gyms, each with two branches, one owner per gym,
 * one branch admin per branch and three members per branch. Built by
 * {@link IntegrationTestSupport#createTenantFixture()} with unique emails, so many fixtures can
 * live in the same database.
 */
public record TenantFixture(GymData gymA, GymData gymB) {

    public record GymData(Gym gym, User owner, BranchData branch1, BranchData branch2) {

        public List<User> allUsers() {
            return Stream.concat(Stream.of(owner),
                    Stream.concat(branch1.allUsers().stream(), branch2.allUsers().stream())).toList();
        }
    }

    public record BranchData(Branch branch, User admin, List<User> members) {

        public List<User> allUsers() {
            return Stream.concat(Stream.of(admin), members.stream()).toList();
        }
    }

    public static List<Long> ids(List<User> users) {
        return users.stream().map(User::getId).toList();
    }
}
