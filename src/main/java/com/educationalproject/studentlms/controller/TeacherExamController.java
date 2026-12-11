package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.ExamResponse;
import com.educationalproject.studentlms.dto.SubmitExamRequest;
import com.educationalproject.studentlms.service.ExamSubmissionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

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

    @GetMapping
    public ResponseEntity<List<ExamResponse>> myExams(Authentication authentication) {
        return ResponseEntity.ok(examService.myExams(authentication.getName()));
    }
}