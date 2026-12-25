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
    /** Optional: the last day students may drop a course themselves, between startDate and endDate. */
    private String dropDeadline;
    /** Optional: the most credits a student may take in it; null: no limit. */
    private Integer creditLimit;

    /** For edits: the version of the record this change starts from (from when it was read). */
    private Integer version;
}
