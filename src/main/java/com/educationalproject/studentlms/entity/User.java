package com.educationalproject.studentlms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    /** Raised on every change; an edit based on an older version is refused (see Versions). */
    @jakarta.persistence.Version
    private Integer version;

    /** Microsoft's permanent id for this person (the "oid" claim), once they have signed in with Microsoft. */
    @Column(name = "external_id", length = 100, unique = true)
    private String externalId;

    @Column(name = "first_name", nullable = false, length = 50)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 50)
    private String lastName;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(length = 30)
    private String phone;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(name = "university_number", unique = true, length = 50)
    private String universityNumber;

    @Column(name = "is_active")
    private Boolean isActive = true;

    /** Set by a one-time code: until the user picks a new password, they can do nothing else. */
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    /** en, az or ru: the language they last used in the LMS, which their emails are written in. */
    @Column(nullable = false, length = 2)
    private String language = "en";

    /** Login tokens issued before this moment are refused. */
    @Column(name = "password_changed_at")
    private LocalDateTime passwordChangedAt;

    /** BCrypt hash of the current one-time login code, or null. The code itself is never stored. */
    @Column(name = "reset_code_hash", length = 100)
    private String resetCodeHash;

    @Column(name = "reset_code_expires_at")
    private LocalDateTime resetCodeExpiresAt;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    public enum Role {
        /** Office staff: students, courses, sections, timetable and rooms; not the admin-only parts. */
        ADMIN, REGISTRAR, TEACHER, STUDENT
    }
}