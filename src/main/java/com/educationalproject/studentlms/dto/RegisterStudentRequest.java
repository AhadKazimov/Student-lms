package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegisterStudentRequest {
    private String firstName;
    private String lastName;
    private String email;
    private String password;
    private String universityNumber;
    private Integer specializationId;
    private Integer admissionYear;
}