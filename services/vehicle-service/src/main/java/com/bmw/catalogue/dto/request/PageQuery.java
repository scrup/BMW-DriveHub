package com.bmw.catalogue.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.data.domain.Sort;

public record PageQuery(
        @Positive Integer page,
        @Positive @Max(100) Integer pageSize,
        @Pattern(regexp = "[a-zA-Z][a-zA-Z0-9]*(,(?i:asc|desc))?") String sort
) {
    public PageQuery {
        page = page == null ? 1 : page;
        pageSize = pageSize == null ? 10 : pageSize;
    }

    public Sort order() {
        if (sort == null) return Sort.unsorted();
        String[] parts = sort.split(",");
        return Sort.by(parts.length == 1 ? Sort.Direction.ASC : Sort.Direction.fromString(parts[1]), parts[0]);
    }
}
