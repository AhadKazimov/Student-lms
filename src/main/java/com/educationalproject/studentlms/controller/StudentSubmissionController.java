package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.FinalGradeResponse;
import com.educationalproject.studentlms.dto.SubmissionResponse;
import com.educationalproject.studentlms.dto.SubmitAssignmentRequest;
import com.educationalproject.studentlms.dto.SubmitFeedbackRequest;
import com.educationalproject.studentlms.dto.TeacherFeedbackResponse;
import com.educationalproject.studentlms.dto.TranscriptResponse;
import com.educationalproject.studentlms.service.GradeCalculationService;
import com.educationalproject.studentlms.service.SubmissionService;
import com.educationalproject.studentlms.service.TeacherFeedbackService;
import com.educationalproject.studentlms.service.TranscriptService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/student")
public class StudentSubmissionController {

    private final SubmissionService submissionService;
    private final GradeCalculationService gradeCalculationService;
    private final TranscriptService transcriptService;
    private final TeacherFeedbackService teacherFeedbackService;

    public StudentSubmissionController(SubmissionService submissionService,
                                       GradeCalculationService gradeCalculationService,
                                       TranscriptService transcriptService,
                                       TeacherFeedbackService teacherFeedbackService) {
        this.submissionService = submissionService;
        this.gradeCalculationService = gradeCalculationService;
        this.transcriptService = transcriptService;
        this.teacherFeedbackService = teacherFeedbackService;
    }

    @PostMapping("/submit")
    public ResponseEntity<SubmissionResponse> submit(@RequestBody SubmitAssignmentRequest request, Authentication authentication) {
        return ResponseEntity.ok(submissionService.submit(authentication.getName(), request));
    }

    @GetMapping("/grade/{courseSectionId}")
    public ResponseEntity<FinalGradeResponse> getMyGrade(@PathVariable Integer courseSectionId, Authentication authentication) {
        FinalGradeResponse response = gradeCalculationService.studentViewGrade(authentication.getName(), courseSectionId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/transcript")
    public ResponseEntity<TranscriptResponse> getMyTranscript(Authentication authentication) {
        return ResponseEntity.ok(transcriptService.getTranscriptByEmail(authentication.getName()));
    }

    @PostMapping("/feedback")
    public ResponseEntity<TeacherFeedbackResponse> submitFeedback(@RequestBody SubmitFeedbackRequest request, Authentication authentication) {
        return ResponseEntity.ok(teacherFeedbackService.submit(authentication.getName(), request));
    }
}