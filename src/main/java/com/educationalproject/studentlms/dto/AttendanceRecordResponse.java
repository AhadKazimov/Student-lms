package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;

/** One marked class: when it was and how the student was marked. */
@Getter
@Setter
public class AttendanceRecordResponse {
    private LocalDate date;
    private String dayOfWeek;
    private LocalTime startTime;
    private LocalTime endTime;
    private String status;
    private String note;
}
