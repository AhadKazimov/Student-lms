package com.educationalproject.studentlms.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/** Read-only views for the teacher screens. */
public final class TeacherViews {

    private TeacherViews() {
    }

    public record ClassSlot(Integer scheduleId, String dayOfWeek, LocalTime startTime, LocalTime endTime,
                            String building, String roomNumber) {
    }

    /** A section the teacher teaches. myRole is the teacher's role in it (e.g. PRIMARY). */
    public record MySection(Integer courseSectionId, String courseCode, String courseName, Integer credits,
                            String sectionCode, Integer semesterId, String semester, LocalDate semesterStart,
                            LocalDate semesterEnd, String status, String myRole, Integer capacity,
                            long activeStudents, List<ClassSlot> classes, LocalDateTime gradesSubmittedAt) {
    }

    /** A student in the section, with their enrollment status and saved final grade. */
    public record Student(Integer studentId, Integer enrollmentId, String firstName, String lastName, String email,
                          String universityNumber, String status, BigDecimal finalGrade, String letterGrade,
                          // On the work graded so far, as a percentage; null before anything is graded.
                          BigDecimal gradeSoFar, String gradeSoFarLetter,
                          // Classes marked absent, classes marked, and whether that is at or over the warning limit.
                          long absent, long marked, boolean overAbsenceLimit) {
    }

    /** submitted: work handed in, and graded: how much of it is graded. gradedWithoutWork: grades of students who handed nothing in. */
    public record AssessmentSummary(Integer assessmentId, String title, String description, String type,
                                    BigDecimal maxPoints, BigDecimal weight, LocalDateTime dueDate,
                                    long submitted, long graded, long gradedWithoutWork, Integer version) {
    }

    /** weightLeft = 100 - totalWeight; activeStudents is how many could submit. */
    public record SectionAssessments(BigDecimal totalWeight, BigDecimal weightLeft, long activeStudents,
                                     List<AssessmentSummary> assessments) {
    }

    /** A student's row for one assessment; the submission fields are null when nothing was submitted.
     *  A grade without submittedAt was given with nothing handed in (an exam on paper, say). */
    public record SubmissionRow(Integer studentId, String studentName, String universityNumber, String enrollmentStatus,
                                Integer submissionId, String status, LocalDateTime submittedAt, boolean late,
                                String textAnswer, String fileUrl, BigDecimal score, String feedback,
                                Integer version, List<FileRef> files) {
    }

    public record AssessmentSubmissions(Integer courseSectionId, String courseCode, String sectionCode,
                                        AssessmentSummary assessment, List<SubmissionRow> rows) {
    }

    /** One student on the attendance list of a class meeting; status is null when not marked yet. */
    public record AttendanceRow(Integer studentId, String studentName, String universityNumber, String status,
                                String note) {
    }

    public record ClassMeeting(Integer scheduleId, Integer courseSectionId, String courseCode, String sectionCode,
                               LocalDate date, String dayOfWeek, LocalTime startTime, LocalTime endTime,
                               List<AttendanceRow> students) {
    }

    public record Rating(Integer rating, String comment, String courseCode, String sectionCode,
                         LocalDateTime createdAt) {
    }

    /** The teacher's anonymous ratings; average is null when there are none. */
    public record MyRatings(BigDecimal average, int count, List<Rating> ratings) {
    }

    public record ClassGrade(Integer studentId, String studentName, BigDecimal finalGrade, String letterGrade) {
    }
}
