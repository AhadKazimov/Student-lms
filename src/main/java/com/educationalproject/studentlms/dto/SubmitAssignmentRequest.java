package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SubmitAssignmentRequest {
    private Integer assessmentId;
    private String fileUrl;
    private String textAnswer;
}