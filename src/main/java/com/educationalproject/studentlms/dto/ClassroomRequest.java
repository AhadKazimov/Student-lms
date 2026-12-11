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
}