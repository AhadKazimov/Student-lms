package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.AllArgsConstructor;

@Getter
@Setter
@AllArgsConstructor
public class LoginResponse {
    private String token;
    private String email;
    private String role;
    /** True when the user must choose a new password before doing anything else. */
    private boolean mustChangePassword;
}