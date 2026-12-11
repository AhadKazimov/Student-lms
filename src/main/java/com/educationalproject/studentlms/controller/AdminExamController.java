package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.ExamResponse;
import com.educationalproject.studentlms.dto.ReviewExamRequest;
import com.educationalproject.studentlms.service.ExamSubmissionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/exams")
public class AdminExamController {

    private final ExamSubmissionService examService;

    public AdminExamController(ExamSubmissionService examService) {
        this.examService = examService;
    }

    @GetMapping
    public ResponseEntity<List<ExamResponse>> list(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(examService.listForAdmin(status));
    }

    @PostMapping("/{id}/review")
    public ResponseEntity<ExamResponse> review(@PathVariable Integer id, @RequestBody ReviewExamRequest request) {
        return ResponseEntity.ok(examService.review(id, request));
    }
}