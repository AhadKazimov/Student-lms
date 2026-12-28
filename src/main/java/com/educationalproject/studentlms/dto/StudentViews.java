package com.educationalproject.studentlms.dto;

import com.educationalproject.studentlms.service.StudyPlanService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/** Read-only views for the student screens. */
public final class StudentViews {

    private StudentViews() {
    }

    /** One of the student's enrollments ("My courses"). */
    public record MyEnrollment(Integer enrollmentId, Integer courseSectionId, String courseCode, String courseName,
                               Integer credits, String sectionCode, String semester, String sectionStatus,
                               String status, LocalDate enrollmentDate, BigDecimal finalGrade, String letterGrade,
                               List<TeacherRef> teachers, boolean gradesSubmitted,
                               // The last day to drop it yourself (null: no deadline); canDrop: allowed today.
                               LocalDate dropUntil, boolean canDrop) {
    }

    public record ClassTime(String dayOfWeek, LocalTime startTime, LocalTime endTime, String building,
                            String roomNumber) {
    }

    public record Prerequisite(String courseCode, String courseName, boolean met) {
    }

    /**
     * A section open for enrollment. seatsLeft is null when the section has no capacity limit.
     * myEnrollmentStatus is the student's own enrollment in it (ACTIVE, DROPPED, ...), or null.
     */
    public record OpenSection(Integer courseSectionId, String courseCode, String courseName, Integer credits,
                              String description, String sectionCode, Integer semesterId, String semester,
                              Integer capacity, long enrolled, Integer seatsLeft, String myEnrollmentStatus,
                              List<TeacherRef> teachers, List<ClassTime> classes,
                              // The last day a student who joins can drop it themselves (null: no deadline).
                              LocalDate dropUntil,
                              // How many wait for a seat, and this student's place in line (1 is next; null: not waiting).
                              long waitlistLength, Long myWaitlistPosition,
                              // The student's section of the same course this semester, if another one: they cannot join this.
                              String inOtherSection,
                              // What the student's study plan says about the course; electiveList: the list it is on.
                              StudyPlanService.Suggestion suggestion, String electiveList,
                              // The best submitted grade so far, or null. canRepeat false: it is good enough to stay.
                              String lastGrade, boolean canRepeat,
                              // It would take the student over the semester's credit limit.
                              boolean overCreditLimit,
                              // Courses to pass first; met: passed, or being taken in an earlier semester.
                              List<Prerequisite> prerequisites) {
    }

    /**
     * The student's own submission for an assessment. score and feedback are set once it is graded. canChange: the
     * student may still replace it, sending back version.
     */
    public record MySubmission(Integer submissionId, String status, LocalDateTime submittedAt, boolean late,
                               BigDecimal score, String feedback, String fileUrl, String textAnswer, List<FileRef> files,
                               Integer version, boolean canChange) {
    }

    /** An assessment of the section and, if the student has submitted, their submission. */
    public record MyAssessment(Integer assessmentId, String title, String description, String type,
                               BigDecimal maxPoints, BigDecimal weight, LocalDateTime dueDate,
                               MySubmission submission) {
    }

    /** A semester that has sections open for enrollment. */
    public record OpenSemester(Integer id, String name,
                               // The most credits a student may take in it (null: no limit), and what this one takes now.
                               Integer creditLimit, long credits, Integer yearOfStudy) {
    }
}
