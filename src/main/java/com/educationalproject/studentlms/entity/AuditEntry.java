package com.educationalproject.studentlms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** One recorded change. Never updated or deleted by the app. */
@Entity
@Table(name = "audit_log")
@Getter
@Setter
public class AuditEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "actor_user_id")
    private Integer actorUserId;

    @Column(name = "actor_email", length = 150)
    private String actorEmail;

    @Column(name = "actor_role", length = 20)
    private String actorRole;

    @Column(nullable = false, length = 50)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 40)
    private String entityType;

    @Column(name = "entity_id")
    private Integer entityId;

    @Column(name = "course_section_id")
    private Integer courseSectionId;

    @Column(name = "subject_user_id")
    private Integer subjectUserId;

    /** JSON: {"before": {...}, "after": {...}} or other facts about the change. */
    @Column(columnDefinition = "TEXT")
    private String details;

    @Column(length = 500)
    private String reason;
}
