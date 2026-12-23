package com.educationalproject.studentlms.util;

/**
 * The change would give enrolled students two classes at the same time. Not forbidden, but the admin decides: answered
 * with 409 and code STUDENT_CLASHES, and sending the request again with allowStudentClashes saves it.
 */
public class StudentClashException extends RuntimeException {

    public static final String CODE = "STUDENT_CLASHES";

    public StudentClashException(int students) {
        super("Enrolled students who would have two classes at the same time: " + students);
    }
}
