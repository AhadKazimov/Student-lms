package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
public class GradeSubmissionRequest {
    private Integer submissionId;
    private BigDecimal score;
    private String feedback;

    /** For edits: the version of the record this change starts from (from when it was read). */
    private Integer version;
}
