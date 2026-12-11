package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

/** A user's login account as the admin sees it (no password hash). */
@Getter
@Setter
public class UserAccountResponse {
    private Integer id;
    private String firstName;
    private String lastName;
    private String email;
    private String role;
    private boolean active;
}
