package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BuildingRequest {
    private String name;
    private String address;

    /** For edits: the version of the record this change starts from (from when it was read). */
    private Integer version;
}
