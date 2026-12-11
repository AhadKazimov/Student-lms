package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReviewExamRequest {
    private String decision;   // APPROVED or REJECTED
    private String comment;    // required when rejecting
}