package com.educationalproject.studentlms.config;

import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import java.time.DateTimeException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.educationalproject.studentlms.util.ServerMessages;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;
import java.util.Objects;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException e) {
        return build(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** Safety net: date/time parsing that does not go through RequestParsing. */
    @ExceptionHandler(DateTimeException.class)
    public ResponseEntity<Map<String, String>> handleBadDate(DateTimeException e) {
        return build(HttpStatus.BAD_REQUEST, "Invalid date or time: " + e.getMessage());
    }

    /** A path or query value of the wrong type, e.g. ?courseSectionId=abc. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleWrongType(MethodArgumentTypeMismatchException e) {
        Class<?> type = e.getRequiredType();
        boolean number = type != null && (Number.class.isAssignableFrom(type)
                || type == int.class || type == long.class);
        return build(HttpStatus.BAD_REQUEST, e.getName() + (number ? " must be a whole number" : " has an invalid value"));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleConflict(IllegalStateException e) {
        return build(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<Map<String, String>> handleForbidden(SecurityException e) {
        return build(HttpStatus.FORBIDDEN, e.getMessage());
    }

    /** Too many failed logins: 429 with Retry-After in seconds. */
    @ExceptionHandler(com.educationalproject.studentlms.security.TooManyAttemptsException.class)
    public ResponseEntity<Map<String, String>> handleTooMany(com.educationalproject.studentlms.security.TooManyAttemptsException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", String.valueOf(e.retryAfterSeconds()))
                .body(Map.of("error", ServerMessages.translate(e.getMessage(), currentRequest())));
    }

    /** An edit based on an older version, or two saves of the same record at the same instant. */
    @ExceptionHandler({com.educationalproject.studentlms.util.StaleVersionException.class,
            org.springframework.dao.OptimisticLockingFailureException.class,
            jakarta.persistence.OptimisticLockException.class})
    public ResponseEntity<Map<String, String>> handleStale(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "error", ServerMessages.translate(com.educationalproject.studentlms.util.StaleVersionException.MESSAGE, currentRequest()),
                "code", com.educationalproject.studentlms.util.StaleVersionException.CODE));
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleTooLarge(RuntimeException e) {
        return build(HttpStatus.CONTENT_TOO_LARGE, "The file is larger than 5 MB. Split it into smaller files.");
    }

    @ExceptionHandler(org.springframework.web.multipart.support.MissingServletRequestPartException.class)
    public ResponseEntity<Map<String, String>> handleMissingFile(Exception e) {
        return build(HttpStatus.BAD_REQUEST, "Choose a CSV file to upload.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrity(DataIntegrityViolationException e) {
        return build(HttpStatus.CONFLICT, "A record with this unique value already exists, or a required reference is invalid.");
    }

    /** The message in the language the request asked for (see ServerMessages). */
    private ResponseEntity<Map<String, String>> build(HttpStatus status, String message) {
        String text = ServerMessages.translate(Objects.toString(message, "Request failed"), currentRequest());
        return ResponseEntity.status(status).body(Map.of("error", text));
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest() : null;
    }
}