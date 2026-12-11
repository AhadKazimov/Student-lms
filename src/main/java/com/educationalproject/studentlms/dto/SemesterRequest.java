package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

/** Dates as "2026-09-01". */
@Getter
@Setter
public class SemesterRequest {
    private Integer academicYearId;
    private String name;
    private String startDate;
    private String endDate;
}
