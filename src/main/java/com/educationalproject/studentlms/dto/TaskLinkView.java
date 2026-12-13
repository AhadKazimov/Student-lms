package com.educationalproject.studentlms.dto;

import java.time.LocalDateTime;

/**
 * An assessment linked in a message, as the viewer sees it. openPath is the screen it opens for the viewer:
 * the grading page at that student's work for a teacher of the section, the course page at that assessment
 * for the student; null when the viewer has no such screen (then the card just names the task).
 * studentName, submissionStatus (SUBMITTED, GRADED, or null if nothing handed in) and submittedAt are about the
 * student whose work it is.
 */
public record TaskLinkView(Integer assessmentId, String title, String type, Integer courseSectionId, String courseCode,
                           String sectionCode, LocalDateTime dueDate, Integer studentId, String studentName,
                           String submissionStatus, LocalDateTime submittedAt, String openPath) {
}
