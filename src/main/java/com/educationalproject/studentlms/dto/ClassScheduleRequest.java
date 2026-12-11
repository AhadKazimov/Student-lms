package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ClassScheduleRequest {
    private Integer courseSectionId;
    private Integer classroomId;
    private String dayOfWeek;
    private String startTime;
    private String endTime;
}