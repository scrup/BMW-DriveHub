package com.bmw.catalogue.dto.response;

import org.springframework.data.domain.Page;

import java.util.List;

public record PaginatedResponse<T>(
        List<T> items,
        long total,
        int page,
        int pageSize,
        int totalPages
) {
    public PaginatedResponse {
        items = List.copyOf(items);
    }

    public static <T> PaginatedResponse<T> from(Page<T> source) {
        return new PaginatedResponse<>(source.getContent(), source.getTotalElements(),
                source.getNumber() + 1, source.getSize(), source.getTotalPages());
    }
}
