package com.educationalproject.studentlms.dto;

import java.time.LocalDateTime;
import java.util.List;

/** Submitting and reopening a section's final grades. */
public final class GradeSubmissionViews {

    private GradeSubmissionViews() {
    }

    /** What submitting returns: when, and the final grade of each active student. */
    public record GradesSubmitted(Integer courseSectionId, LocalDateTime submittedAt,
                                  List<TeacherViews.ClassGrade> grades) {
    }

    /** The admin's reason for reopening a section's grades. */
    public record ReopenRequest(String reason) {
    }
}
