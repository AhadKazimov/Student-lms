package com.educationalproject.studentlms.util;

import org.springframework.data.domain.PageRequest;

/** The page and size parameters of every paged endpoint: page from 0, size 1 to 200 (50 when not given). */
public final class Paging {

    public static final int DEFAULT_SIZE = 50;
    public static final int MAX_SIZE = 200;

    private Paging() {
    }

    /** Unsorted: each query states its own complete order, so no row appears twice or goes missing between pages. */
    public static PageRequest of(Integer page, Integer size) {
        int p = page == null ? 0 : page;
        int s = size == null ? DEFAULT_SIZE : size;
        if (p < 0) {
            throw new IllegalArgumentException("page must be 0 or more");
        }
        if (s < 1 || s > MAX_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_SIZE);
        }
        return PageRequest.of(p, s);
    }

    /** A size alone (for lists that go back by id, like messages). */
    public static int size(Integer size) {
        return of(0, size).getPageSize();
    }

    /** A search text: trimmed, null when blank. */
    public static String query(String q) {
        return q == null || q.isBlank() ? null : q.trim();
    }
}
