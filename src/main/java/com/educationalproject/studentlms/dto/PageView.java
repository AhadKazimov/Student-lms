package com.educationalproject.studentlms.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * One page of a longer list: the items, which page this is (from 0), the page size, and how many there are
 * in all. Every paged endpoint answers in this shape.
 */
public record PageView<T>(List<T> items, int page, int size, long total) {

    /** The page's records turned into views; the mapper gets the whole page at once, so it can look things up in bulk. */
    public static <E, T> PageView<T> of(Page<E> page, Function<List<E>, List<T>> mapper) {
        List<T> items = page.isEmpty() ? List.of() : mapper.apply(page.getContent());
        return new PageView<>(items, page.getNumber(), page.getSize(), page.getTotalElements());
    }
}
