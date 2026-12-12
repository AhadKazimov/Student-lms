package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CourseRequest {
    private Integer departmentId;
    private String courseCode;
    private String courseName;
    private String description;
    private Integer credits;

    /** For edits: the version of the record this change starts from (from when it was read). */
    private Integer version;
}
