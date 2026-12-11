package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
public class AssessmentResponse {
    private Integer assessmentId;
    private String title;
    private String type;
    private BigDecimal maxPoints;
    private BigDecimal weight;
    private String sectionCode;
}