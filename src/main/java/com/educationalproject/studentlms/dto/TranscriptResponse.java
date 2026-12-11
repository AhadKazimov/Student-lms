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
}