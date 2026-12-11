package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
public class FinalGradeResponse {
    private Integer studentId;
    private Integer courseSectionId;
    private BigDecimal finalGrade;
    private String letterGrade;
    private List<AssessmentGradeDetail> breakdown;
}