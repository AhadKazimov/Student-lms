package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.AttendanceRequest;
import com.educationalproject.studentlms.service.AttendanceService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/teacher")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @PostMapping("/attendance")
    public ResponseEntity<String> markAttendance(@RequestBody AttendanceRequest request, Authentication authentication) {
        String result = attendanceService.markAttendance(authentication.getName(), request);
        return ResponseEntity.ok(result);
    }
}