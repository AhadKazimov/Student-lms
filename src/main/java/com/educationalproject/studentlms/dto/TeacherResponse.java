package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TeacherResponse {
    private Integer teacherId;
    private String firstName;
    private String lastName;
    private String email;
    private String departmentName;
    private String specializationName;
    private String academicTitle;
    private String officeNumber;
    /** The new account's one-time login code, shown only in this reply. */
    private String oneTimeCode;
    private java.time.LocalDateTime codeExpiresAt;
    /** The code was also queued as an email to the user. */
    private boolean codeEmailed;
}
