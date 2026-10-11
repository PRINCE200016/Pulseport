package com.pulseport.common;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Set;

/**
 * Restricts ?sort= to an allow-list. Lists of users must use it: sort fields are entity properties,
 * so without it a caller could order results by password_hash and learn about other rows.
 */
public final class SortGuard {

    private SortGuard() {}

    public static Pageable allow(Pageable pageable, Set<String> allowed) {
        for (Sort.Order order : pageable.getSort()) {
            if (!allowed.contains(order.getProperty())) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Cannot sort by '" + order.getProperty() + "'",
                        List.of(new ApiResponse.FieldErrorItem("sort", "Allowed: " + String.join(", ", allowed.stream().sorted().toList()))));
            }
        }
        return pageable;
    }
}
