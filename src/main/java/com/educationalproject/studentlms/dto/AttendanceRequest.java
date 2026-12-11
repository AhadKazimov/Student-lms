package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AttendanceRequest {
    private Integer scheduleId;
    private Integer studentId;
    private String date;
    private String status;
    private String note;
}