package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** Replaces an assessment's details. A missing dueDate clears it. */
@Getter
@Setter
public class UpdateAssessmentRequest {
    private String title;
    private String description;
    private String type;
    private BigDecimal maxPoints;
    private BigDecimal weight;
    private String dueDate;

    /** For edits: the version of the record this change starts from (from when it was read). */
    private Integer version;
}
