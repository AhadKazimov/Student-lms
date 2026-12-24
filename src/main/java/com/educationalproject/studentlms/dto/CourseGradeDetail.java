package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
public class CourseGradeDetail {
    private String courseCode;
    private String courseName;
    private Integer credits;
    private String sectionCode;
    /** When it was taken: a course can be taken again in a later semester. */
    private String semester;
    private BigDecimal finalGrade;
    private String letterGrade;
}