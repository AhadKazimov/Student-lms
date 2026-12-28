package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
public class TranscriptResponse {
    private Integer studentId;
    private BigDecimal cumulativeGpa;
    private Integer totalCreditsCompleted;
    private List<CourseGradeDetail> courses;

    // Whose it is, for the printed transcript.
    private String studentName;
    private String universityNumber;
    private String specializationName;
    private String departmentName;
    private Integer admissionYear;
    /** A StudentStatus by name. */
    private String status;
    private Integer graduationYear;
    /** app.university.name, or null when it is not set. */
    private String universityName;
}