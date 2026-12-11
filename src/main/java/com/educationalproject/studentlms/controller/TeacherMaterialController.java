package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.MaterialRequest;
import com.educationalproject.studentlms.dto.MaterialResponse;
import com.educationalproject.studentlms.service.MaterialService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/teacher")
public class TeacherMaterialController {

    private final MaterialService materialService;

    public TeacherMaterialController(MaterialService materialService) {
        this.materialService = materialService;
    }

    @PostMapping("/materials")
    public ResponseEntity<MaterialResponse> postMaterial(@RequestBody MaterialRequest request, Authentication authentication) {
        String teacherEmail = authentication.getName();
        MaterialResponse response = materialService.postMaterial(teacherEmail, request);
        return ResponseEntity.ok(response);
    }
}