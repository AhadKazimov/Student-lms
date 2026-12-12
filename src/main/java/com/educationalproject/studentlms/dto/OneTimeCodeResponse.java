package com.educationalproject.studentlms.dto;

import java.time.LocalDateTime;

/**
 * A one-time login code, shown once: only its hash is stored. The user logs in with it instead of a password
 * before expiresAt, once, and must then choose a new password. emailed: also queued as an email to the user.
 */
public record OneTimeCodeResponse(Integer userId, String email, String code, LocalDateTime expiresAt,
                                  boolean emailed) {

    public OneTimeCodeResponse(Integer userId, String email, String code, LocalDateTime expiresAt) {
        this(userId, email, code, expiresAt, false);
    }
}
