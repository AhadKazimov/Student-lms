package com.educationalproject.studentlms.util;

import java.util.regex.Pattern;

/**
 * Input checks for request fields (text, emails, passwords, ids, numbers).
 * Failures throw IllegalArgumentException, which GlobalExceptionHandler returns as 400.
 */
public final class InputValidation {

    public static final int MIN_PASSWORD_LENGTH = 8;
    /** BCrypt only uses the first 72 bytes of a password. */
    public static final int MAX_PASSWORD_LENGTH = 72;

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private InputValidation() {
    }

    /** Returns the trimmed value; rejects null, blank, or longer than maxLength. */
    public static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        String v = value.strip();
        if (v.length() > maxLength) {
            throw new IllegalArgumentException(field + " must be at most " + maxLength + " characters");
        }
        return v;
    }

    /** Returns the trimmed email; rejects missing, too long or badly formatted addresses. */
    public static String requireEmail(String value) {
        String email = requireText(value, "email", 150);
        if (!EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("email must be a valid email address");
        }
        return email;
    }

    /** Checks the password as given (not trimmed: spaces are allowed in passwords). */
    public static String requirePassword(String value) {
        return requirePassword(value, "password");
    }

    /** A new password: 8 to 72 characters (72 is the most BCrypt uses). */
    public static String requirePassword(String value, String field) {
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException(field + " is required");
        }
        if (value.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(field + " must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (value.length() > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(field + " must be at most " + MAX_PASSWORD_LENGTH + " characters");
        }
        return value;
    }

    /** Returns the trimmed value, or null when missing or blank; rejects longer than maxLength. */
    public static String optionalText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return requireText(value, field, maxLength);
    }

    /** Null is allowed; otherwise the number must be within min..max. */
    public static Integer optionalRange(Integer value, String field, int min, int max) {
        if (value != null && (value < min || value > max)) {
            throw new IllegalArgumentException(field + " must be between " + min + " and " + max);
        }
        return value;
    }

    public static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
