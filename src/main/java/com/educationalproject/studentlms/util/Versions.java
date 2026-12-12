package com.educationalproject.studentlms.util;

/**
 * Every edit sends back the version of the record it started from. If the record has changed since, the edit is
 * refused, so two people editing the same thing cannot silently overwrite each other. (Two saves in the very same
 * instant are caught by JPA's own version check when the change is written.)
 */
public final class Versions {

    private Versions() {
    }

    public static void check(Integer current, Integer sent) {
        if (sent == null) {
            throw new IllegalArgumentException("version is required: send the version you read with the record");
        }
        if (!sent.equals(current == null ? 0 : current)) {
            throw new StaleVersionException();
        }
    }
}
