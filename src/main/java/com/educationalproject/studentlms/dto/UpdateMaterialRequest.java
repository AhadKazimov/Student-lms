package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

/** Replaces a material's details. */
@Getter
@Setter
public class UpdateMaterialRequest {
    private String title;
    private String description;
    private String fileUrl;
    private String materialType;

    /** For edits: the version of the record this change starts from (from when it was read). */
    private Integer version;
}
