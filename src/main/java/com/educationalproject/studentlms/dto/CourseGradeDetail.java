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
    /** False for an attempt at a repeated course whose other attempt was better: it is not in the GPA or credits. */
    private boolean counted;
    /** Set when an exam retake was graded: the final grade before it. */
    private BigDecimal gradeBeforeRetake;
    private String letterBeforeRetake;
}