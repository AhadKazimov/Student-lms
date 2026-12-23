package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.ExamResponse;
import com.educationalproject.studentlms.dto.SubmitExamRequest;
import com.educationalproject.studentlms.service.ExamSubmissionService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/teacher/exams")
public class TeacherExamController {

    private final ExamSubmissionService examService;

    public TeacherExamController(ExamSubmissionService examService) {
        this.examService = examService;
    }

    @PostMapping
    public ResponseEntity<ExamResponse> submit(@RequestBody SubmitExamRequest request, Authentication authentication) {
        return ResponseEntity.ok(examService.submit(authentication.getName(), request));
    }

    /** The same with files: a form with the same fields and one "files" part per file. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ExamResponse submitWithFiles(@RequestParam Integer courseSectionId, @RequestParam String examType,
                                        @RequestParam(required = false) String fileUrl,
                                        @RequestParam(required = false) List<MultipartFile> files,
                                        Authentication authentication) throws IOException {
        SubmitExamRequest request = new SubmitExamRequest();
        request.setCourseSectionId(courseSectionId);
        request.setExamType(examType);
        request.setFileUrl(fileUrl);
        return examService.submit(authentication.getName(), request, Uploads.of(files));
    }

    @GetMapping
    public ResponseEntity<List<ExamResponse>> myExams(Authentication authentication) {
        return ResponseEntity.ok(examService.myExams(authentication.getName()));
    }
}