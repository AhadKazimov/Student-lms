package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegisterStudentRequest {
    private String firstName;
    private String lastName;
    private String email;
    private String universityNumber;
    private Integer specializationId;
    private Integer admissionYear;
    /** Also send the login code to the new user by email (when email is set up). Ignored by the CSV import. */
    private Boolean emailCode;
}
