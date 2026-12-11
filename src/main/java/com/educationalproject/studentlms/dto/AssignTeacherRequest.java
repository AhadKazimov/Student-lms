package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AssignTeacherRequest {
    private Integer teacherId;
    private Integer courseSectionId;
}