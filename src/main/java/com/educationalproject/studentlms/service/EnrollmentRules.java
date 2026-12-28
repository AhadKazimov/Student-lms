package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.ScheduleClash;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * What must hold before a student becomes active in a section, both when they enroll and when an admin reinstates
 * them: within one semester, one section per course, and no two classes at the same time. Another semester is
 * another matter: a failed course can be taken again, and its classes never meet with this term's.
 * Students also keep to limitProblem, which staff may override.
 */
final class EnrollmentRules {

    private EnrollmentRules() {
    }

    /** Nobody on leave, graduated or withdrawn joins a section or its waitlist. Call with the student locked. */
    static void requireActive(com.educationalproject.studentlms.repository.StudentRepository students, Student student) {
        var status = com.educationalproject.studentlms.entity.StudentStatus.of(students.findStatus(student.getId()));
        if (status != com.educationalproject.studentlms.entity.StudentStatus.ACTIVE) {
            throw new IllegalStateException("Only active students can enroll. Current status: " + status.text());
        }
    }

    static void requireFits(EnrollmentRepository enrollments, ClassScheduleRepository schedules,
                            Student student, CourseSection section) {
        List<Enrollment> sameCourse = enrollments.findActiveInOtherSectionsOfCourse(
                student.getId(), section.getCourse().getId(), section.getSemester().getId(), section.getId());
        if (!sameCourse.isEmpty()) {
            CourseSection other = sameCourse.get(0).getCourseSection();
            throw new IllegalStateException("Already enrolled in " + other.getCourse().getCourseCode() + " section "
                    + other.getSectionCode() + " this semester: only one section of a course at a time");
        }
        List<ScheduleClash> clashes = schedules.findStudentClashes(student.getId(), section.getId());
        if (!clashes.isEmpty()) {
            ClassSchedule other = clashes.get(0).teacherSchedule();
            CourseSection otherSection = other.getCourseSection();
            throw new IllegalStateException("Clashes with the class of " + otherSection.getCourse().getCourseCode()
                    + " section " + otherSection.getSectionCode() + " on " + other.getDayOfWeek() + " "
                    + other.getStartTime() + "-" + other.getEndTime());
        }
    }

    /** Good enough that the course may not be taken again; a D may be improved, and an F has to be. */
    static final java.util.Set<String> NO_REPEAT = java.util.Set.of("A", "B", "C");

    /**
     * What keeps the student out of a section that would otherwise fit, or null: they passed the course with C or
     * better, have not passed its prerequisites, or it would take them over the semester's credit limit.
     */
    static String limitProblem(EnrollmentRepository enrollments, Student student, CourseSection section) {
        var course = section.getCourse();
        String passed = enrollments.findSubmittedLetters(student.getId(), course.getId()).stream()
                .filter(NO_REPEAT::contains).sorted().findFirst().orElse(null);
        if (passed != null) {
            return course.getCourseCode() + " is already passed with grade " + passed
                    + ": only a course graded D or F can be taken again";
        }
        List<Course> missing = missingPrerequisites(enrollments, student, section);
        if (!missing.isEmpty()) {
            return course.getCourseCode() + " has prerequisites not passed yet: "
                    + missing.stream().map(Course::getCourseCode).collect(Collectors.joining(", "));
        }
        Integer limit = section.getSemester().getCreditLimit();
        if (limit != null) {
            long credits = enrollments.sumCredits(student.getId(), section.getSemester().getId())
                    + (course.getCredits() == null ? 0 : course.getCredits());
            if (credits > limit) {
                return "This would make " + credits + " credits in " + section.getSemester().getName()
                        + "; the limit is " + limit;
            }
        }
        return null;
    }

    /**
     * Whether these enrollments meet a prerequisite for a course in that semester: it is passed (D or better, once
     * submitted), or being taken in an earlier semester, because students enroll before those grades are in.
     * searchOpen has the same rule for "only sections I can join".
     */
    static boolean meets(Collection<Enrollment> taken, Course prerequisite, Semester semester) {
        return taken.stream().filter(e -> e.getCourseSection().getCourse().getId().equals(prerequisite.getId())).anyMatch(e -> {
            CourseSection s = e.getCourseSection();
            if (s.gradesLocked()) {
                return !"DROPPED".equals(e.getStatus()) && e.getFinalGrade() != null && e.getLetterGrade() != null
                        && !"F".equals(e.getLetterGrade());
            }
            return "ACTIVE".equals(e.getStatus()) && !"CANCELLED".equals(s.getStatus())
                    && s.getSemester().getStartDate() != null && semester.getStartDate() != null
                    && s.getSemester().getStartDate().isBefore(semester.getStartDate());
        });
    }

    static List<Course> missingPrerequisites(EnrollmentRepository enrollments, Student student, CourseSection section) {
        return section.getCourse().getPrerequisites().isEmpty() ? List.of()
                : missingPrerequisites(enrollments.findByStudentId(student.getId()), section);
    }

    /** The section's prerequisites that these enrollments (all of one student) do not meet, by code. */
    static List<Course> missingPrerequisites(Collection<Enrollment> taken, CourseSection section) {
        return section.getCourse().getPrerequisites().stream().filter(p -> !meets(taken, p, section.getSemester()))
                .sorted(java.util.Comparator.comparing(Course::getCourseCode)).toList();
    }

    static List<String> prerequisiteCodes(Course course) {
        return course.getPrerequisites().stream().map(Course::getCourseCode).sorted().toList();
    }

    /** For students themselves: refuses what limitProblem finds. */
    static void requireWithinLimits(EnrollmentRepository enrollments, Student student, CourseSection section) {
        String problem = limitProblem(enrollments, student, section);
        if (problem != null) {
            throw new IllegalStateException(problem);
        }
    }
}
