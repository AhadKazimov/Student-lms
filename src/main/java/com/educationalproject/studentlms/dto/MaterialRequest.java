package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MaterialRequest {
    private Integer courseSectionId;
    private String title;
    private String description;
    private String fileUrl;
    private String materialType;
}