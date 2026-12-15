package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * The admin moves an account to another role. The profile fields are needed only when the account has never had
 * that role before: a new student needs a specialization, an admission year and (if the account has none) a
 * university number; a new teacher needs a department.
 */
@Getter
@Setter
public class ChangeRoleRequest {
    private String role;
    private Integer specializationId;
    private Integer admissionYear;
    private String universityNumber;
    private Integer departmentId;
    private String academicTitle;
    private String officeNumber;
}
