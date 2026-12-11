package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.RegisterTeacherRequest;
import com.educationalproject.studentlms.dto.TeacherResponse;
import com.educationalproject.studentlms.service.TeacherService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/teachers")
public class TeacherController {

    private final TeacherService teacherService;

    public TeacherController(TeacherService teacherService) {
        this.teacherService = teacherService;
    }

    @PostMapping("/register")
    public ResponseEntity<TeacherResponse> register(@RequestBody RegisterTeacherRequest request) {
        TeacherResponse response = teacherService.registerTeacher(request);
        return ResponseEntity.ok(response);
    }
}