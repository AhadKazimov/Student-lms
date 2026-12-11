package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TeacherFeedbackResponse {
    private Integer feedbackId;
    private Integer rating;
    private String comment;
    private String sectionCode;
}