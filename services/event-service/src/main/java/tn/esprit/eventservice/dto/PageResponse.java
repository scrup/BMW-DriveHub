package tn.esprit.eventservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.domain.Page;

import java.util.ArrayList;
import java.util.List;

/**
 * Generic paginated response aligned with the frontend {@code PaginatedResponse<T>} contract.
 * Uses 1-based page indexing ({@code page >= 1}).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PageResponse<T> {

    @Builder.Default
    private List<T> items = new ArrayList<>();

    private long total;
    private int page;
    private int pageSize;
    private int totalPages;

    public static <T> PageResponse<T> from(Page<?> springPage, List<T> mappedItems) {
        return PageResponse.<T>builder()
                .items(mappedItems == null ? new ArrayList<>() : new ArrayList<>(mappedItems))
                .total(springPage.getTotalElements())
                .page(springPage.getNumber() + 1)
                .pageSize(springPage.getSize())
                .totalPages(Math.max(1, springPage.getTotalPages()))
                .build();
    }
}
