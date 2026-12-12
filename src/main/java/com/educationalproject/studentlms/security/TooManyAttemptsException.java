package com.educationalproject.studentlms.security;

/** Too many failed logins: answered with 429 and a Retry-After header. */
public class TooManyAttemptsException extends RuntimeException {

    private final long retryAfterSeconds;

    public TooManyAttemptsException(long retryAfterSeconds) {
        super("Too many failed logins. Try again in " + Math.max(1, (retryAfterSeconds + 59) / 60) + " minutes.");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
