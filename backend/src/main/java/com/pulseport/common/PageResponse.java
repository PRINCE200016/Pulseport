package com.pulseport.common;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageResponse<T> {

    private List<T> items;
    private int page;
    private int size;
    private long totalItems;
    private int totalPages;

    public static <T> PageResponse<T> from(Page<T> springPage) {
        return PageResponse.<T>builder()
                .items(springPage.getContent())
                .page(springPage.getNumber())
                .size(springPage.getSize())
                .totalItems(springPage.getTotalElements())
                .totalPages(springPage.getTotalPages())
                .build();
    }

    public static <T, R> PageResponse<R> from(Page<T> springPage, List<R> transformedItems) {
        return PageResponse.<R>builder()
                .items(transformedItems)
                .page(springPage.getNumber())
                .size(springPage.getSize())
                .totalItems(springPage.getTotalElements())
                .totalPages(springPage.getTotalPages())
                .build();
    }
}
