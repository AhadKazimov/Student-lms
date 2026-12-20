package com.educationalproject.studentlms.dto;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
public class FinalGradeResponse {
    private Integer studentId;
    private Integer courseSectionId;
    private BigDecimal finalGrade;
    private String letterGrade;
    /**
     * The grade on the work graded so far, as a percentage (null while nothing is graded): what the student is
     * on track for. finalGrade counts ungraded work as 0, so mid-term it is low however well they do.
     */
    private BigDecimal gradedPercent;
    private String gradedLetter;
    private List<AssessmentGradeDetail> breakdown;
}