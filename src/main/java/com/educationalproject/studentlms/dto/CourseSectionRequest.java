package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CourseSectionRequest {
    private Integer courseId;
    private Integer semesterId;
    private String sectionCode;
    private Integer capacity;
}