package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegisterTeacherRequest {
    private String firstName;
    private String lastName;
    private String email;
    private Integer departmentId;
    private Integer specializationId;
    private String academicTitle;
    private String officeNumber;
    /** Also send the login code to the new user by email (when email is set up). Ignored by the CSV import. */
    private Boolean emailCode;
}
