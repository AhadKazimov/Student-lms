package com.educationalproject.studentlms.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Converts text from requests into enums, dates and times.
 * Every failure throws IllegalArgumentException with a message naming the field,
 * which GlobalExceptionHandler returns as 400 Bad Request.
 */
public final class RequestParsing {

    private RequestParsing() {
    }

    /** Case-insensitive, ignores surrounding spaces. */
    public static <E extends Enum<E>> E parseEnum(Class<E> type, String value, String field) {
        String v = required(value, field).toUpperCase();
        try {
            return Enum.valueOf(type, v);
        } catch (IllegalArgumentException e) {
            String allowed = Arrays.stream(type.getEnumConstants())
                    .map(Enum::name)
                    .collect(Collectors.joining(", "));
            throw new IllegalArgumentException(field + " must be one of " + allowed);
        }
    }

    public static LocalDate parseDate(String value, String field) {
        return parse(value, field, LocalDate::parse, "a date like 2026-12-31");
    }

    public static LocalDateTime parseDateTime(String value, String field) {
        return parse(value, field, LocalDateTime::parse, "a date and time like 2026-12-31T23:59");
    }

    public static LocalTime parseTime(String value, String field) {
        return parse(value, field, LocalTime::parse, "a time like 09:30");
    }

    private static <T> T parse(String value, String field, Function<String, T> parser, String expected) {
        String v = required(value, field);
        try {
            return parser.apply(v);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(field + " must be " + expected);
        }
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.strip();
    }
}
