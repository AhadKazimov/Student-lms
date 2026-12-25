package com.educationalproject.studentlms.util;

/**
 * Staff would enroll a student over the semester's credit limit, or in a course they already passed well. Not
 * forbidden to staff: answered with 409 and code ENROLLMENT_LIMIT, and sending it again with anyway enrolls them.
 */
public class EnrollmentLimitException extends RuntimeException {

    public static final String CODE = "ENROLLMENT_LIMIT";

    public EnrollmentLimitException(String message) {
        super(message);
    }
}
