package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
public class SubmissionResponse {
    private Integer submissionId;
    private String assessmentTitle;
    private String status;
    private BigDecimal score;
    private String feedback;
}