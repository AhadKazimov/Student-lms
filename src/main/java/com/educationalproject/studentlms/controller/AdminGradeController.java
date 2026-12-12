package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.GradeSubmissionViews.ReopenRequest;
import com.educationalproject.studentlms.service.GradeSubmissionService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Reopening a section whose final grades were submitted. */
@RestController
@RequestMapping("/api/admin/course-sections")
public class AdminGradeController {

    private final GradeSubmissionService gradeSubmissions;

    public AdminGradeController(GradeSubmissionService gradeSubmissions) {
        this.gradeSubmissions = gradeSubmissions;
    }

    /** Unlocks the section so the teacher can change grades and submit again. The reason goes into the audit log. */
    @PostMapping("/{id}/reopen-grades")
    public Map<String, String> reopen(@PathVariable Integer id, @RequestBody ReopenRequest request) {
        gradeSubmissions.reopen(id, request == null ? null : request.reason());
        return Map.of("message", "Grades reopened; the teacher must submit them again");
    }
}
