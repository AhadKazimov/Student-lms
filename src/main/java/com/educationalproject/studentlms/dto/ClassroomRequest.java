package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ClassroomRequest {
    private Integer buildingId;
    private String roomNumber;
    private Integer capacity;
    private String roomType;

    /** For edits: the version of the record this change starts from (from when it was read). */
    private Integer version;
}
