package com.pulseport.member;

import com.pulseport.auth.User;
import com.pulseport.auth.UserRepository;
import com.pulseport.common.ApiResponse;
import com.pulseport.common.BusinessException;
import com.pulseport.common.ErrorCode;
import com.pulseport.member.dto.PhoneMatchDto;
import com.pulseport.security.Role;
import com.pulseport.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Duplicate phones within one gym (Round 1 #7, D68). A shared phone is allowed (families share one), so
 * staff are warned and confirm; it is never checked across gyms. Phones are compared in the canonical
 * form of {@link com.pulseport.common.PhoneNumbers}, which every write path stores.
 */
@Component
@RequiredArgsConstructor
public class PhoneMatches {

    static final String MESSAGE = "This phone number already belongs to a member of this gym. Add anyway?";

    private final UserRepository userRepository;

    /** The other members of the gym with this phone, as the caller may see them; null when there are none. */
    public PhoneMatchDto find(Long gymId, String phone, Long exceptUserId) {
        return findAll(gymId, List.of(phone), exceptUserId).get(phone);
    }

    /** Per phone, the members of the gym using it (only phones in use appear). */
    public Map<String, PhoneMatchDto> findAll(Long gymId, Collection<String> phones, Long exceptUserId) {
        if (phones.isEmpty()) return Map.of();
        Map<String, List<User>> byPhone = userRepository.findMembersOfGymByPhones(gymId, phones).stream()
                .filter(u -> !Objects.equals(u.getId(), exceptUserId))
                .collect(Collectors.groupingBy(User::getPhone, LinkedHashMap::new, Collectors.toList()));
        Map<String, PhoneMatchDto> result = new LinkedHashMap<>();
        byPhone.forEach((phone, users) -> result.put(phone, visibleTo(users)));
        return result;
    }

    /** Per member (by id), the other members of the gym with the same phone; members without one are absent. */
    public Map<Long, PhoneMatchDto> forMembers(Long gymId, Collection<User> members) {
        List<String> phones = members.stream().map(User::getPhone).filter(Objects::nonNull).distinct().toList();
        if (phones.isEmpty()) return Map.of();
        Map<String, List<User>> byPhone = userRepository.findMembersOfGymByPhones(gymId, phones).stream()
                .collect(Collectors.groupingBy(User::getPhone));
        Map<Long, PhoneMatchDto> result = new LinkedHashMap<>();
        for (User member : members) {
            List<User> others = byPhone.getOrDefault(member.getPhone(), List.of()).stream()
                    .filter(u -> !u.getId().equals(member.getId())).toList();
            if (!others.isEmpty()) result.put(member.getId(), visibleTo(others));
        }
        return result;
    }

    private static PhoneMatchDto visibleTo(List<User> users) {
        Long ownBranch = TenantContext.getRole() == Role.BRANCH_ADMIN ? TenantContext.getBranchId() : null;
        List<PhoneMatchDto.Member> visible = users.stream()
                .filter(u -> ownBranch == null || ownBranch.equals(u.getBranchId()))
                .map(u -> new PhoneMatchDto.Member(u.getId(), u.getUserCode(), u.getFullName(), u.getBranchId(), u.getStatus()))
                .toList();
        return new PhoneMatchDto(visible, visible.size() < users.size());
    }

    /** 409 PHONE_IN_USE unless confirmed: the caller repeats the request with confirmDuplicatePhone true. */
    public void requireConfirmed(Long gymId, String phone, Long exceptUserId, Boolean confirmed) {
        if (Boolean.TRUE.equals(confirmed)) return;
        PhoneMatchDto match = find(gymId, phone, exceptUserId);
        if (match != null) {
            throw new BusinessException(ErrorCode.PHONE_IN_USE, MESSAGE,
                    List.of(new ApiResponse.FieldErrorItem("phone", "Already used by another member of this gym"))).withData(match);
        }
    }
}
