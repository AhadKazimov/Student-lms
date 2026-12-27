package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import org.springframework.stereotype.Component;

/**
 * Tells the teachers of a section that a student left it: by dropping it themselves, or taken out by an admin or
 * registrar; and the office, when another course of the student requires this one. Email kind STUDENT_DROPPED, which teachers can turn off; each is written in the teacher's language.
 */
@Component
public class DropNotice {

    private final Notifications notifications;
    private final PrerequisiteService prerequisites;

    public DropNotice(Notifications notifications, PrerequisiteService prerequisites) {
        this.prerequisites = prerequisites;
        this.notifications = notifications;
    }

    /** Call in the transaction of the drop: the emails are queued only if it commits. */
    public void studentLeft(Enrollment enrollment, boolean byThemselves) {
        CourseSection section = enrollment.getCourseSection();
        User u = enrollment.getStudent().getUser();
        String student = u.getFirstName() + " " + u.getLastName()
                + (u.getUniversityNumber() == null ? "" : " (" + u.getUniversityNumber() + ")");
        String course = GradeSubmissionService.courseName(section);
        String text = byThemselves
                ? student + " dropped " + course + ". Their work, grades and attendance so far are kept."
                : student + " was taken out of " + course
                        + " by an administrator. Their work, grades and attendance so far are kept.";
        notifications.sendToTeachersOf(section.getId(), EmailKind.STUDENT_DROPPED, "Student left " + course, text,
                "/sections/" + section.getId());
        prerequisites.tellStaff(section, java.util.List.of(enrollment.getStudent().getId()));
    }
}
