package com.educationalproject.studentlms.mail;

import com.educationalproject.studentlms.entity.User;

import java.util.Set;

/** The kinds of email the LMS sends, who gets them, and whether they can be turned off. */
public enum EmailKind {
    ACCOUNT_CODE(false, "Login codes for your account"),
    GRADES_AVAILABLE(true, "Final grades of a course are available", User.Role.STUDENT),
    EXAM_RETAKE(true, "Your exam retake was arranged, cancelled or graded", User.Role.STUDENT),
    WORK_GRADED(true, "Your work in a course was graded", User.Role.STUDENT),
    NEW_ASSESSMENT(true, "A new assessment in one of your courses", User.Role.STUDENT),
    ANNOUNCEMENT(true, "Your teacher posted an announcement", User.Role.STUDENT),
    DUE_SOON(true, "An assessment is due within 24 hours and you have not handed it in", User.Role.STUDENT),
    ABSENT(true, "You were marked absent", User.Role.STUDENT),
    ATTENDANCE_WARNING(true, "Your absences in a course passed the limit", User.Role.STUDENT),
    WAITLIST_ENROLLED(false, "A seat opened and you were enrolled from the waitlist", User.Role.STUDENT),
    WAITLIST_LOST(false, "A seat opened, but you could no longer be enrolled and lost your waitlist place", User.Role.STUDENT),
    GRADES_REOPENED(true, "Final grades of your section were reopened", User.Role.TEACHER),
    EXAM_REVIEWED(true, "Your exam paper was approved or rejected", User.Role.TEACHER),
    EXAM_RETAKE_TO_GRADE(true, "A student will retake an exam in your section", User.Role.TEACHER),
    STUDENT_DROPPED(true, "A student left one of your sections", User.Role.TEACHER),
    STUDENT_ABSENCES(true, "A student's absences in your section passed the limit", User.Role.TEACHER),
    EXAM_TO_REVIEW(true, "An exam paper is waiting for approval", User.Role.ADMIN),
    MESSAGE_REPORTED(true, "Someone reported a message", User.Role.ADMIN),
    PREREQUISITE_FAILED(true, "Students failed or left a course that another of their courses requires", User.Role.ADMIN, User.Role.REGISTRAR),
    NEW_MESSAGE(true, "A new message (at most one email per conversation per hour)");

    /** Who can get it; empty for everyone. */
    private final Set<User.Role> audience;
    private final boolean optional;
    private final String label;

    EmailKind(boolean optional, String label, User.Role... audience) {
        this.audience = Set.of(audience);
        this.optional = optional;
        this.label = label;
    }

    public boolean canTurnOff() {
        return optional;
    }

    /** Whether it is in the notifications list too: not login codes (secret) and messages (they have a counter). */
    public boolean inApp() {
        return this != ACCOUNT_CODE && this != NEW_MESSAGE;
    }

    public String label() {
        return label;
    }

    public boolean isFor(User.Role role) {
        return audience.isEmpty() || audience.contains(role);
    }
}
