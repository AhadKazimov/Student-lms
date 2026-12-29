package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
public class StudentDetailResponse {
    private Integer studentId;
    private String firstName;
    private String lastName;
    private String email;
    private String universityNumber;
    private String specializationName;
    private String departmentName;
    private Integer admissionYear;
    /** The year the student is in now, or null (see StudyYear). */
    private Integer yearOfStudy;
    private BigDecimal currentGpa;
    /** ACTIVE, ON_LEAVE, GRADUATED or WITHDRAWN. */
    private String status;
    /** Set when the student graduates. */
    private Integer graduationYear;
    /** False once the account has moved to another role; the student record stays for its grades. */
    private boolean studentAccount;
    /** app.university.name, for the printed proof of study; null when it is not set. */
    private String universityName;
}