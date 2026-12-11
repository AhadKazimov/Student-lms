package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SubmitFeedbackRequest {
    private Integer teacherId;
    private Integer courseSectionId;
    private Integer rating;
    private String comment;
}