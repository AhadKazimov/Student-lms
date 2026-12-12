package com.educationalproject.studentlms.dto;

import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.List;

/** What GET /api/admin/audit returns. */
public final class AuditViews {

    private AuditViews() {
    }

    /**
     * One entry. section is "CS101-A (Fall 2026)" or null; subjectName is the user the change was about.
     * details is the stored JSON as an object ({"before": {...}, "after": {...}, ...}) or null.
     */
    public record AuditView(Long id, LocalDateTime at, Integer actorUserId, String actorEmail, String actorRole,
                            String action, String entityType, Integer entityId,
                            Integer sectionId, String section, Integer subjectUserId, String subjectName,
                            JsonNode details, String reason) {
    }

    /** One page, newest first. page counts from 0. */
    public record AuditPage(List<AuditView> items, int page, int size, long total) {
    }
}
