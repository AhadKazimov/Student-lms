package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TeacherResponse {
    private Integer teacherId;
    private String firstName;
    private String lastName;
    private String email;
    private String departmentName;
    private String specializationName;
    private String academicTitle;
    private String officeNumber;
}