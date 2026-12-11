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
}
