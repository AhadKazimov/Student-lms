package com.educationalproject.studentlms.util;

/**
 * The record changed since the client read it: answered with 409 and code STALE_VERSION, so the screen can offer
 * to reload instead of overwriting someone else's change.
 */
public class StaleVersionException extends RuntimeException {

    public static final String MESSAGE = "Someone else changed this since you opened it. Reload to see their change.";
    public static final String CODE = "STALE_VERSION";

    public StaleVersionException() {
        super(MESSAGE);
    }
}
