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

    /** For edits: the version of the record this change starts from (from when it was read). */
    private Integer version;

    /** Save even though enrolled students would then have two classes at the same time. */
    private boolean allowStudentClashes;
}
