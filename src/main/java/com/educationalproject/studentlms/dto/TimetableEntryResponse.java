package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalTime;
import java.util.List;

/** One weekly class in a student's timetable. */
@Getter
@Setter
public class TimetableEntryResponse {
    private Integer scheduleId;
    private String dayOfWeek;
    private LocalTime startTime;
    private LocalTime endTime;
    private Integer courseSectionId;
    private String courseCode;
    private String courseName;
    private String sectionCode;
    private String semester;
    /** The class meets weekly between these days; null when the semester has no dates. */
    private java.time.LocalDate semesterStart;
    private java.time.LocalDate semesterEnd;
    private String building;
    private String roomNumber;
    private List<TeacherRef> teachers;
}
