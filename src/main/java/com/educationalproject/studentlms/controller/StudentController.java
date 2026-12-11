package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.RegisterStudentRequest;
import com.educationalproject.studentlms.dto.StudentResponse;
import com.educationalproject.studentlms.service.StudentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/students")
public class StudentController {

    private final StudentService studentService;

    public StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    @PostMapping("/register")
    public ResponseEntity<StudentResponse> register(@RequestBody RegisterStudentRequest request) {
        StudentResponse response = studentService.registerStudent(request);
        return ResponseEntity.ok(response);
    }
}