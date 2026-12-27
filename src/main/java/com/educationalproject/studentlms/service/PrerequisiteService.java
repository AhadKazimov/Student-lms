package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AdminViews.FailedPrerequisiteView;
import com.educationalproject.studentlms.dto.AdminViews.MissingView;
import com.educationalproject.studentlms.dto.AdminViews.PrerequisiteView;
import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.CourseRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.util.Paging;
import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Which courses must be passed before a course; admins and registrars set them. See EnrollmentRules for the rule itself. */
@Service
@Transactional
public class PrerequisiteService {

    private final CourseRepository courses;
    private final EnrollmentRepository enrollments;
    private final AuditService audit;
    private final Notifications notifications;

    public PrerequisiteService(CourseRepository courses, EnrollmentRepository enrollments, AuditService audit,
                               Notifications notifications) {
        this.notifications = notifications;
        this.courses = courses;
        this.enrollments = enrollments;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<PrerequisiteView> of(Integer courseId) {
        return course(courseId).getPrerequisites().stream()
                .sorted(Comparator.comparing(Course::getCourseCode))
                .map(p -> new PrerequisiteView(p.getId(), p.getCourseCode(), p.getCourseName())).toList();
    }

    public void add(Integer courseId, Integer prerequisiteId) {
        Course course = course(courseId);
        Course prerequisite = course(InputValidation.requireValue(prerequisiteId, "courseId"));
        if (course.getId().equals(prerequisite.getId())) {
            throw new IllegalArgumentException("A course cannot be its own prerequisite");
        }
        if (course.getPrerequisites().stream().anyMatch(p -> p.getId().equals(prerequisite.getId()))) {
            throw new IllegalStateException(prerequisite.getCourseCode() + " is already a prerequisite of " + course.getCourseCode());
        }
        // In a circle, nobody could ever take any of the courses.
        if (requires(prerequisite, course.getId())) {
            throw new IllegalStateException(prerequisite.getCourseCode() + " cannot be a prerequisite of " + course.getCourseCode()
                    + ": it requires that course itself");
        }
        course.getPrerequisites().add(prerequisite);
        audit.record(AuditService.event("COURSE_CHANGED", "course", courseId).after(describe(course, prerequisite)));
    }

    public void remove(Integer courseId, Integer prerequisiteId) {
        Course course = course(courseId);
        Course prerequisite = course(prerequisiteId);
        if (course.getPrerequisites().removeIf(p -> p.getId().equals(prerequisiteId))) {
            audit.record(AuditService.event("COURSE_CHANGED", "course", courseId).before(describe(course, prerequisite)));
        }
    }

    // ---------- students who failed one after enrolling ----------

    /** Students in a course who failed or left one it requires, until staff drop them or let them stay. */
    @Transactional(readOnly = true)
    public PageView<FailedPrerequisiteView> failed(Integer page, Integer size) {
        return PageView.of(enrollments.findFailedPrerequisites(Paging.of(page, size)), list -> {
            Map<Integer, List<Enrollment>> taken = enrollments
                    .findByStudentIdIn(list.stream().map(e -> e.getStudent().getId()).distinct().toList()).stream()
                    .collect(Collectors.groupingBy(e -> e.getStudent().getId()));
            return list.stream().map(e -> {
                CourseSection s = e.getCourseSection();
                User u = e.getStudent().getUser();
                List<Enrollment> mine = taken.get(e.getStudent().getId());
                return new FailedPrerequisiteView(e.getId(), e.getStudent().getId(), u.getFirstName() + " " + u.getLastName(),
                        u.getEmail(), s.getId(), s.getCourse().getCourseCode(), s.getCourse().getCourseName(),
                        s.getSectionCode(), s.getSemester().getName(),
                        EnrollmentRules.missingPrerequisites(mine, s).stream()
                                .map(p -> new MissingView(p.getCourseCode(), p.getCourseName(), failedGrade(mine, p))).toList());
            }).toList();
        });
    }

    /**
     * These students just got their final grades in this section, or left it: tells the admins and registrars when
     * that puts any of them on the list above. Submitting the same grades again the same day tells nobody twice.
     */
    public void tellStaff(CourseSection section, Collection<Integer> studentIds) {
        if (studentIds.isEmpty()) {
            return;
        }
        Course required = section.getCourse();
        List<Enrollment> found = enrollments.findFailedPrerequisite(required.getId(), studentIds);
        if (found.isEmpty()) {
            return;
        }
        Map<Integer, List<Enrollment>> taken = enrollments
                .findByStudentIdIn(found.stream().map(e -> e.getStudent().getId()).distinct().toList()).stream()
                .collect(Collectors.groupingBy(e -> e.getStudent().getId()));
        // They may be on the list because of another course, and have passed this one.
        List<Integer> students = found.stream()
                .filter(e -> EnrollmentRules.missingPrerequisites(taken.get(e.getStudent().getId()), e.getCourseSection()).stream()
                        .anyMatch(p -> p.getId().equals(required.getId())))
                .map(e -> e.getStudent().getId()).distinct().sorted().toList();
        if (!students.isEmpty()) {
            String course = required.getCourseCode() + " " + required.getCourseName();
            notifications.sendToStaff(EmailKind.PREREQUISITE_FAILED, "Required course not passed: " + course,
                    "Students in a course that requires " + course + " who did not pass it: " + students.size()
                            + ". Drop them or let them stay.",
                    "/admin/failed-prerequisites", "failed:" + section.getId() + ":" + students.hashCode(), Duration.ofDays(1));
        }
    }

    /** The student stays in the course without its prerequisites. */
    public void waive(Integer enrollmentId) {
        Enrollment e = enrollments.findById(enrollmentId)
                .orElseThrow(() -> new IllegalArgumentException("Enrollment not found: " + enrollmentId));
        if (!"ACTIVE".equals(e.getStatus())) {
            throw new IllegalStateException("This student is no longer in the course");
        }
        if (!e.isPrerequisitesWaived()) {
            e.setPrerequisitesWaived(true);
            audit.record(AuditService.event("PREREQUISITES_WAIVED", "enrollment", e.getId())
                    .section(e.getCourseSection().getId()).student(e.getStudent()));
        }
    }

    /** Their submitted grade in a course they have not passed, or null when there is none. */
    private static String failedGrade(List<Enrollment> mine, Course course) {
        return mine.stream().filter(e -> e.getCourseSection().getCourse().getId().equals(course.getId()))
                .filter(e -> !"DROPPED".equals(e.getStatus()) && e.getCourseSection().gradesLocked() && e.getFinalGrade() != null)
                .map(Enrollment::getLetterGrade).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    // ---------- helpers ----------

    /** Whether the course requires the other one, directly or through its own prerequisites. */
    private static boolean requires(Course course, Integer otherId) {
        Deque<Course> open = new ArrayDeque<>(List.of(course));
        Set<Integer> seen = new HashSet<>();
        while (!open.isEmpty()) {
            for (Course p : open.pop().getPrerequisites()) {
                if (p.getId().equals(otherId)) {
                    return true;
                }
                if (seen.add(p.getId())) {
                    open.add(p);
                }
            }
        }
        return false;
    }

    private static Map<String, Object> describe(Course course, Course prerequisite) {
        return AuditService.values("courseCode", course.getCourseCode(), "prerequisite", prerequisite.getCourseCode());
    }

    private Course course(Integer id) {
        return courses.findById(id).orElseThrow(() -> new IllegalArgumentException("Course not found: " + id));
    }
}
