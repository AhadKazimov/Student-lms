package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegisterTeacherRequest {
    private String firstName;
    private String lastName;
    private String email;
    private String password;
    private Integer departmentId;
    private Integer specializationId;
    private String academicTitle;
    private String officeNumber;
}