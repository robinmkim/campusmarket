package com.example.campusmarket.common;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** Stable paging envelope; Spring's own Page JSON is explicitly not a supported contract. */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {
    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> map) {
        return new PageResponse<>(page.getContent().stream().map(map).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
