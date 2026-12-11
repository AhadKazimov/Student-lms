package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.SectionAttendanceResponse;
import com.educationalproject.studentlms.dto.TimetableEntryResponse;
import com.educationalproject.studentlms.service.StudentTimetableService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/student")
public class StudentTimetableController {

    private final StudentTimetableService studentTimetableService;

    public StudentTimetableController(StudentTimetableService studentTimetableService) {
        this.studentTimetableService = studentTimetableService;
    }

    /** The student's weekly timetable; optionally only one semester. */
    @GetMapping("/schedule")
    public ResponseEntity<List<TimetableEntryResponse>> getSchedule(
            @RequestParam(required = false) Integer semesterId, Authentication authentication) {
        return ResponseEntity.ok(studentTimetableService.getWeeklySchedule(authentication.getName(), semesterId));
    }

    /** The student's attendance per section; optionally only one section. */
    @GetMapping("/attendance")
    public ResponseEntity<List<SectionAttendanceResponse>> getAttendance(
            @RequestParam(required = false) Integer courseSectionId, Authentication authentication) {
        return ResponseEntity.ok(studentTimetableService.getAttendance(authentication.getName(), courseSectionId));
    }
}
