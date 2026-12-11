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
    private Integer yearLevel;
    private BigDecimal currentGpa;
    private String status;
}