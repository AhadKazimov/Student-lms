package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MaterialResponse {
    private Integer materialId;
    private String title;
    private String description;
    private String fileUrl;
    private String materialType;
    private String courseSectionCode;
    /** Send it back when editing (see Versions). */
    private Integer version;
}