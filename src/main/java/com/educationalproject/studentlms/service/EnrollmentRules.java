package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.ScheduleClash;

import java.util.List;

/**
 * What must hold before a student becomes active in a section, both when they enroll and when an admin reinstates
 * them: within one semester, one section per course, and no two classes at the same time. Another semester is
 * another matter: a failed course can be taken again, and its classes never meet with this term's.
 */
final class EnrollmentRules {

    private EnrollmentRules() {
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
}
