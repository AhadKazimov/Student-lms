package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
public class CreateAssessmentRequest {
    private Integer courseSectionId;
    private String title;
    private String description;
    private String type;
    private BigDecimal maxPoints;
    private BigDecimal weight;
    private String dueDate;
}