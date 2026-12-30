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

    @ExceptionHandler(com.educationalproject.studentlms.service.assistant.AssistantUnavailableException.class)
    public ResponseEntity<Map<String, String>> handleNoAssistant(RuntimeException e) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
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

    /** Two requests waited for each other's records, or one waited too long; trying again works. */
    @ExceptionHandler(org.springframework.dao.PessimisticLockingFailureException.class)
    public ResponseEntity<Map<String, String>> handleLocked(Exception e) {
        return build(HttpStatus.CONFLICT, "Someone else is changing the same records right now. Try again.");
    }

    /** A warning the admin may override. */
    @ExceptionHandler(com.educationalproject.studentlms.util.StudentClashException.class)
    public ResponseEntity<Map<String, String>> handleStudentClash(com.educationalproject.studentlms.util.StudentClashException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "error", ServerMessages.translate(e.getMessage(), currentRequest()),
                "code", com.educationalproject.studentlms.util.StudentClashException.CODE));
    }

    /** A warning staff may override when they enroll a student. */
    @ExceptionHandler(com.educationalproject.studentlms.util.EnrollmentLimitException.class)
    public ResponseEntity<Map<String, String>> handleEnrollmentLimit(com.educationalproject.studentlms.util.EnrollmentLimitException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "error", ServerMessages.translate(e.getMessage(), currentRequest()),
                "code", com.educationalproject.studentlms.util.EnrollmentLimitException.CODE));
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleTooLarge(org.springframework.web.multipart.MaxUploadSizeExceededException e) {
        boolean csv = e.getMaxUploadSize() == com.educationalproject.studentlms.controller.AdminImportController.MAX_BYTES;
        return build(HttpStatus.CONTENT_TOO_LARGE, csv ? "The file is larger than 5 MB. Split it into smaller files."
                : "The upload is too large: at most 5 files of 10 MB each");
    }

    @ExceptionHandler(org.springframework.web.multipart.support.MissingServletRequestPartException.class)
    public ResponseEntity<Map<String, String>> handleMissingFile(Exception e) {
        return build(HttpStatus.BAD_REQUEST, "Choose a CSV file to upload.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrity(DataIntegrityViolationException e) {
        return build(HttpStatus.CONFLICT, "A record with this unique value already exists, or a required reference is invalid.");
    }

    // ----- Requests the app cannot read. Without these, Spring answers in its own shape ({"timestamp", "status",
    // "error": "Bad Request", "path"}), which says little and is not translated.

    /** A body that is not JSON, or a field of the wrong type, e.g. "courseSectionId": "abc". */
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableBody(Exception e) {
        String field = null;
        for (Throwable t = e; t != null && field == null; t = t.getCause()) {
            if (t instanceof tools.jackson.databind.DatabindException d && !d.getPath().isEmpty()) {
                field = d.getPath().stream().map(r -> r.getPropertyName() != null ? r.getPropertyName()
                        : "[" + r.getIndex() + "]").collect(java.util.stream.Collectors.joining("."));
            }
        }
        return build(HttpStatus.BAD_REQUEST, field != null ? field + " has a value of the wrong type"
                : "The request body is not valid JSON");
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, String>> handleMissingParameter(
            org.springframework.web.bind.MissingServletRequestParameterException e) {
        return build(HttpStatus.BAD_REQUEST, e.getParameterName() + " is required");
    }

    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, String>> handleMediaType(Exception e) {
        return build(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Send the request body as JSON (Content-Type: application/json)");
    }

    /** The path exists, but not for this method; the Allow header lists the ones that work. */
    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, String>> handleMethod(org.springframework.web.HttpRequestMethodNotSupportedException e) {
        ResponseEntity<Map<String, String>> r = build(HttpStatus.METHOD_NOT_ALLOWED, e.getMethod() + " is not allowed here");
        return e.getSupportedHttpMethods() == null ? r
                : ResponseEntity.status(r.getStatusCode()).allow(e.getSupportedHttpMethods().toArray(new org.springframework.http.HttpMethod[0]))
                .body(r.getBody());
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(org.springframework.web.servlet.resource.NoResourceFoundException e) {
        return build(HttpStatus.NOT_FOUND, "Not found: /" + e.getResourcePath());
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