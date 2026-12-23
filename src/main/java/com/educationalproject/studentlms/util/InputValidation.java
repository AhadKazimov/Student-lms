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

    private static final Pattern LINK = Pattern.compile("(?i)^https?://\\S+$");

    /** Longest comment or description: in any script it fits a TEXT column, which holds 64 KB. */
    public static final int MAX_COMMENT = 10_000;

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
        if (value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(field + " is too long: letters outside English count twice, " + MAX_PASSWORD_LENGTH
                    + " in all");
        }
        return value;
    }

    /** Passwords too common to allow, compared ignoring case. */
    private static final java.util.Set<String> COMMON_PASSWORDS = java.util.Set.of(
            "password", "password1", "password12", "password123", "passw0rd", "p@ssw0rd", "12345678", "123456789",
            "1234567890", "11111111", "00000000", "87654321", "qwertyui", "qwerty12", "qwerty123", "qwertyuiop",
            "1q2w3e4r", "1qaz2wsx", "zaq12wsx", "abc12345", "abcd1234", "iloveyou", "letmein1", "welcome1",
            "welcome123", "admin123", "admin1234", "administrator", "trustno1", "sunshine", "princess", "football",
            "baseball", "dragon12", "monkey12", "student1", "student123", "teacher1", "teacher123", "university",
            "changeme", "changeme1");

    /**
     * A password a user chooses: 8 to 72 characters, not their email address (or its name part),
     * and not one of the most common passwords.
     */
    public static String requireNewPassword(String value, String field, String email) {
        requirePassword(value, field);
        String lower = value.toLowerCase();
        if (email != null) {
            String e = email.toLowerCase();
            if (lower.equals(e) || lower.equals(e.contains("@") ? e.substring(0, e.indexOf('@')) : e)) {
                throw new IllegalArgumentException(field + " must not be your email address");
            }
        }
        if (COMMON_PASSWORDS.contains(lower)) {
            throw new IllegalArgumentException(field + " is too common; choose one that is harder to guess");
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

    /** A link the app shows for others to click: null when missing, else http(s) only, never javascript: or the like. */
    public static String optionalLink(String value, String field) {
        String link = optionalText(value, field, 500);
        if (link != null && !LINK.matcher(link).matches()) {
            throw new IllegalArgumentException(field + " must be a link that starts with http:// or https://");
        }
        return link;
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
