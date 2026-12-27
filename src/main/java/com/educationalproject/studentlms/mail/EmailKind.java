package com.educationalproject.studentlms.mail;

import com.educationalproject.studentlms.entity.User;

/** The kinds of email the LMS sends, who gets them, and whether they can be turned off. */
public enum EmailKind {
    ACCOUNT_CODE(null, false, "Login codes for your account"),
    GRADES_AVAILABLE(User.Role.STUDENT, true, "Final grades of a course are available"),
    EXAM_RETAKE(User.Role.STUDENT, true, "Your exam retake was arranged, cancelled or graded"),
    WORK_GRADED(User.Role.STUDENT, true, "Your work in a course was graded"),
    NEW_ASSESSMENT(User.Role.STUDENT, true, "A new assessment in one of your courses"),
    ANNOUNCEMENT(User.Role.STUDENT, true, "Your teacher posted an announcement"),
    DUE_SOON(User.Role.STUDENT, true, "An assessment is due within 24 hours and you have not handed it in"),
    ABSENT(User.Role.STUDENT, true, "You were marked absent"),
    ATTENDANCE_WARNING(User.Role.STUDENT, true, "Your absences in a course passed the limit"),
    WAITLIST_ENROLLED(User.Role.STUDENT, false, "A seat opened and you were enrolled from the waitlist"),
    WAITLIST_LOST(User.Role.STUDENT, false, "A seat opened, but you could no longer be enrolled and lost your waitlist place"),
    GRADES_REOPENED(User.Role.TEACHER, true, "Final grades of your section were reopened"),
    EXAM_REVIEWED(User.Role.TEACHER, true, "Your exam paper was approved or rejected"),
    EXAM_RETAKE_TO_GRADE(User.Role.TEACHER, true, "A student will retake an exam in your section"),
    STUDENT_DROPPED(User.Role.TEACHER, true, "A student left one of your sections"),
    STUDENT_ABSENCES(User.Role.TEACHER, true, "A student's absences in your section passed the limit"),
    NEW_MESSAGE(null, true, "A new message (at most one email per conversation per hour)");

    /** Who can get it; null for everyone. */
    private final User.Role audience;
    private final boolean optional;
    private final String label;

    EmailKind(User.Role audience, boolean optional, String label) {
        this.audience = audience;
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
        return audience == null || audience == role;
    }
}
