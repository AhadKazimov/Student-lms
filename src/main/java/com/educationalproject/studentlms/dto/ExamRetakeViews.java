package com.educationalproject.studentlms.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class ExamRetakeViews {

    /**
     * An exam retake. While score is null it waits for the teacher, and scoreToPass is the least that passes the
     * course; afterwards previousGrade is the final grade before it and finalGrade the one now.
     */
    public record RetakeView(Integer enrollmentId, Integer studentId, String studentName, Integer courseSectionId,
                             String courseCode, String courseName, String assessment, BigDecimal maxPoints,
                             LocalDateTime examAt, String place, BigDecimal scoreToPass, BigDecimal score,
                             BigDecimal previousGrade, String previousLetter, BigDecimal finalGrade, String letterGrade) {
    }

    public record AllowRetakeRequest(LocalDateTime examAt, String place) {
    }

    public record RetakeScoreRequest(BigDecimal score) {
    }
}
