package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EnrollmentResponse {
    private Integer enrollmentId;
    private String courseCode;
    private String courseName;
    private String sectionCode;
    private String status;
}