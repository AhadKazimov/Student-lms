package com.educationalproject.studentlms.dto;

import java.time.LocalDateTime;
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
    private LocalDateTime submittedAt;
    private LocalDateTime dueDate;
    /** True when submitted after the assessment's due date. Late work is accepted. */
    private boolean late;
}