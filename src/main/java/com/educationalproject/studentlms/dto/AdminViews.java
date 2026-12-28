package com.educationalproject.studentlms.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Read-only list items for the admin screens. */
public final class AdminViews {

    private AdminViews() {
    }

    public record DepartmentView(Integer id, String code, String name, Integer version) {
    }

    public record SpecializationView(Integer id, String code, String name, Integer departmentId, String departmentCode,
                                     Integer version) {
    }

    /** Every view of an editable record carries its version: send it back with an edit. */
    public record SemesterView(Integer id, String name, String academicYear, LocalDate startDate, LocalDate endDate,
                               Integer academicYearId, Integer version,
                               // The semester's own last day to drop; null: the default (dropUntil says which day that is)
                               LocalDate dropDeadline, LocalDate dropUntil,
                               // The most credits a student may take in it; null: no limit
                               Integer creditLimit) {
    }

    public record AcademicYearView(Integer id, String name, LocalDate startDate, LocalDate endDate, long semesters,
                                   Integer version) {
    }

    /** One login account; studentId or teacherId is set for students and teachers. */
    public record UserView(Integer id, String firstName, String lastName, String email, String role, boolean active,
                           String universityNumber, Integer studentId, Integer teacherId) {
    }

    public record CourseView(Integer id, String courseCode, String courseName, String description, Integer credits,
                             Integer departmentId, String departmentCode, Integer version,
                             // Codes of the courses to pass first.
                             List<String> prerequisites) {
    }

    /** A student in a course who failed or left some of its prerequisites; letterGrade null: no final grade in it. */
    public record FailedPrerequisiteView(Integer enrollmentId, Integer studentId, String studentName, String email,
                                         Integer courseSectionId, String courseCode, String courseName,
                                         String sectionCode, String semester, List<MissingView> missing) {
    }

    public record MissingView(String courseCode, String courseName, String letterGrade) {
    }

    public record PrerequisiteView(Integer courseId, String courseCode, String courseName) {
    }

    /** The admin dashboard: counts, and the first few sections that need attention (see the counts for all). */
    public record DashboardView(long activeStudents, long activeTeachers, long sections,
                                List<SectionView> withoutTeacher, long withoutTeacherCount,
                                List<SectionView> nearlyFull, long nearlyFullCount,
                                // Students in a course who failed or left one it requires, in any semester.
                                long failedPrerequisiteCount,
                                // Active students who have passed everything in their study plan.
                                long readyToGraduateCount) {
    }

    /** A student who has finished their study plan; unfinished: courses they are still in, to settle first. */
    public record GraduateView(Integer studentId, String studentName, String email, String specializationName,
                               Integer admissionYear, int credits, long unfinished) {
    }

    public record SectionView(Integer id, Integer courseId, String courseCode, String courseName,
                              Integer semesterId, String semester, String sectionCode, String status,
                              Integer capacity, long enrolled, List<TeacherRef> teachers,
                              java.time.LocalDateTime gradesSubmittedAt, Integer version) {
    }

    public record BuildingView(Integer id, String name, String address, Integer version) {
    }

    public record ClassroomView(Integer id, Integer buildingId, String building, String roomNumber,
                                Integer capacity, String roomType, Integer version) {
    }

    public record ScheduleView(Integer id, Integer courseSectionId, String courseCode, String sectionCode,
                               String semester, String dayOfWeek, LocalTime startTime, LocalTime endTime,
                               Integer classroomId, String building, String roomNumber, List<TeacherRef> teachers,
                               Integer version) {
    }

    public record EnrollmentView(Integer id, Integer studentId, Integer userId, String studentName, String email,
                                 String status, LocalDate enrollmentDate, java.math.BigDecimal finalGrade,
                                 String letterGrade) {
    }
}
