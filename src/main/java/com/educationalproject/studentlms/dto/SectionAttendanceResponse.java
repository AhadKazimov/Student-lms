package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/** A student's attendance in one section: counts, rate and every marked class (newest first). */
@Getter
@Setter
public class SectionAttendanceResponse {
    private Integer courseSectionId;
    private String courseCode;
    private String courseName;
    private String sectionCode;
    private int present;
    private int late;
    private int excused;
    private int absent;
    private int total;
    /** Percentage of marked classes attended (present or late); null when nothing is marked yet. */
    private BigDecimal attendanceRate;
    /** Whether the absences are at or over the limit (warnPercent of the marked classes, after enough are marked). */
    private boolean overAbsenceLimit;
    private int warnPercent;
    private List<AttendanceRecordResponse> records;
}
