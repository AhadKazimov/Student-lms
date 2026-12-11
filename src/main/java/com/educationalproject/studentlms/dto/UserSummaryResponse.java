package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserSummaryResponse {
    private Integer userId;
    private String fullName;
    private String email;
    private String role;
}
