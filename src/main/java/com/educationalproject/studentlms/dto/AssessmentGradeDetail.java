package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
public class AssessmentGradeDetail {
    private String title;
    private String type;
    private BigDecimal score;
    private BigDecimal maxPoints;
    private BigDecimal weight;
    private BigDecimal contribution;
    private String status;
    /** The score is from an exam retake. */
    private boolean retake;
}