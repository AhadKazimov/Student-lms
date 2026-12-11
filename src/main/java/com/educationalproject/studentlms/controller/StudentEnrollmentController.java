package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.EnrollRequest;
import com.educationalproject.studentlms.dto.EnrollmentResponse;
import com.educationalproject.studentlms.dto.MaterialResponse;
import com.educationalproject.studentlms.service.StudentEnrollmentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/student")
public class StudentEnrollmentController {

    private final StudentEnrollmentService studentEnrollmentService;

    public StudentEnrollmentController(StudentEnrollmentService studentEnrollmentService) {
        this.studentEnrollmentService = studentEnrollmentService;
    }

    @PostMapping("/enroll")
    public ResponseEntity<EnrollmentResponse> enroll(@RequestBody EnrollRequest request, Authentication authentication) {
        EnrollmentResponse response = studentEnrollmentService.enroll(authentication.getName(), request);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/materials/{courseSectionId}")
    public ResponseEntity<List<MaterialResponse>> getMaterials(@PathVariable Integer courseSectionId, Authentication authentication) {
        List<MaterialResponse> materials = studentEnrollmentService.getMaterialsForSection(authentication.getName(), courseSectionId);
        return ResponseEntity.ok(materials);
    }
}