package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SpecializationRequest {
    private Integer departmentId;
    private String code;
    private String name;

    /** For edits: the version of the record this change starts from (from when it was read). */
    private Integer version;
}
