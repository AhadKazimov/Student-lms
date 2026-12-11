package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CalculateGradeRequest {
    private Integer courseSectionId;
    private Integer studentId;
}