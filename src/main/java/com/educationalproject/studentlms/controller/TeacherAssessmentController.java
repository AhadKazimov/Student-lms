package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.AssessmentResponse;
import com.educationalproject.studentlms.dto.CalculateGradeRequest;
import com.educationalproject.studentlms.dto.CreateAssessmentRequest;
import com.educationalproject.studentlms.dto.FinalGradeResponse;
import com.educationalproject.studentlms.dto.GradeSubmissionRequest;
import com.educationalproject.studentlms.dto.SubmissionResponse;
import com.educationalproject.studentlms.service.AssessmentService;
import com.educationalproject.studentlms.service.GradeCalculationService;
import com.educationalproject.studentlms.service.SubmissionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/teacher")
public class TeacherAssessmentController {

    private final AssessmentService assessmentService;
    private final SubmissionService submissionService;
    private final GradeCalculationService gradeCalculationService;

    public TeacherAssessmentController(AssessmentService assessmentService,
                                       SubmissionService submissionService,
                                       GradeCalculationService gradeCalculationService) {
        this.assessmentService = assessmentService;
        this.submissionService = submissionService;
        this.gradeCalculationService = gradeCalculationService;
    }

    @PostMapping("/assessments")
    public ResponseEntity<AssessmentResponse> createAssessment(@RequestBody CreateAssessmentRequest request, Authentication authentication) {
        return ResponseEntity.ok(assessmentService.createAssessment(authentication.getName(), request));
    }

    @PostMapping("/grade")
    public ResponseEntity<SubmissionResponse> gradeSubmission(@RequestBody GradeSubmissionRequest request, Authentication authentication) {
        return ResponseEntity.ok(submissionService.grade(authentication.getName(), request));
    }

    /** Only for a grade given with nothing handed in. */
    @org.springframework.web.bind.annotation.DeleteMapping("/grade/{submissionId}")
    public ResponseEntity<Void> removeGrade(@org.springframework.web.bind.annotation.PathVariable Integer submissionId,
                                            @org.springframework.web.bind.annotation.RequestParam(required = false) Integer version,
                                            Authentication authentication) {
        submissionService.removeGrade(authentication.getName(), submissionId, version);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/calculate-grade")
    public ResponseEntity<FinalGradeResponse> calculateGrade(@RequestBody CalculateGradeRequest request, Authentication authentication) {
        FinalGradeResponse response = gradeCalculationService.teacherCalculate(
                authentication.getName(), request.getCourseSectionId(), request.getStudentId());
        return ResponseEntity.ok(response);
    }
}