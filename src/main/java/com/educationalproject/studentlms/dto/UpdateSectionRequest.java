package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

/** Course and semester cannot change; make a new section for that. */
@Getter
@Setter
public class UpdateSectionRequest {
    private String sectionCode;
    private Integer capacity;
    private String status;

    /** For edits: the version of the record this change starts from (from when it was read). */
    private Integer version;

    /** Save even though enrolled students would then have two classes at the same time. */
    private boolean allowStudentClashes;
}
