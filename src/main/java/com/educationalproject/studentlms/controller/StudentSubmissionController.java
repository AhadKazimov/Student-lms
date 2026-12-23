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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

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

    /** The same with files: a form with assessmentId, optional textAnswer and fileUrl, and one "files" part per file. */
    @PostMapping(value = "/submit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<SubmissionResponse> submitWithFiles(@RequestParam Integer assessmentId,
                                                              @RequestParam(required = false) String textAnswer,
                                                              @RequestParam(required = false) String fileUrl,
                                                              @RequestParam(required = false) List<MultipartFile> files,
                                                              Authentication authentication) throws IOException {
        SubmitAssignmentRequest request = new SubmitAssignmentRequest();
        request.setAssessmentId(assessmentId);
        request.setTextAnswer(textAnswer);
        request.setFileUrl(fileUrl);
        return ResponseEntity.ok(submissionService.submit(authentication.getName(), request, Uploads.of(files)));
    }

    /** Replaces your own work, until the due date and while it is not graded. */
    @PutMapping("/submissions/{id}")
    public SubmissionResponse replace(@PathVariable Integer id, @RequestBody SubmissionService.ReplaceWork request,
                                      Authentication authentication) {
        return submissionService.replace(authentication.getName(), id, request, List.of());
    }

    /** The same with files: "files" are added, and those whose ids are in "removeFiles" are deleted. */
    @PutMapping(value = "/submissions/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SubmissionResponse replaceWithFiles(@PathVariable Integer id, @RequestParam(required = false) String textAnswer,
                                               @RequestParam(required = false) String fileUrl,
                                               @RequestParam(required = false) Integer version,
                                               @RequestParam(required = false) List<Integer> removeFiles,
                                               @RequestParam(required = false) List<MultipartFile> files,
                                               Authentication authentication) throws IOException {
        return submissionService.replace(authentication.getName(), id,
                new SubmissionService.ReplaceWork(textAnswer, fileUrl, version, removeFiles), Uploads.of(files));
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