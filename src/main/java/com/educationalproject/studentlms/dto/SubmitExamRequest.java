package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SubmitExamRequest {
    private Integer courseSectionId;
    private String examType;   // e.g. MIDTERM, FINAL
    private String fileUrl;
}