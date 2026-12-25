package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AdminViews.PrerequisiteView;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.repository.CourseRepository;
import com.educationalproject.studentlms.util.InputValidation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Which courses must be passed before a course; admins and registrars set them. See EnrollmentRules for the rule itself. */
@Service
@Transactional
public class PrerequisiteService {

    private final CourseRepository courses;
    private final AuditService audit;

    public PrerequisiteService(CourseRepository courses, AuditService audit) {
        this.courses = courses;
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

    private static java.util.Map<String, Object> describe(Course course, Course prerequisite) {
        return AuditService.values("courseCode", course.getCourseCode(), "prerequisite", prerequisite.getCourseCode());
    }

    private Course course(Integer id) {
        return courses.findById(id).orElseThrow(() -> new IllegalArgumentException("Course not found: " + id));
    }
}
