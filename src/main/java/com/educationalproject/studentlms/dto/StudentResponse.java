package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StudentResponse {
    private Integer studentId;
    private String firstName;
    private String lastName;
    private String email;
    private String specializationName;
    private Integer admissionYear;
    /** The new account's one-time login code, shown only in this reply. */
    private String oneTimeCode;
    private java.time.LocalDateTime codeExpiresAt;
}
