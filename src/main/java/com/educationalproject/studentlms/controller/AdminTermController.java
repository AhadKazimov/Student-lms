package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.AcademicYearRequest;
import com.educationalproject.studentlms.dto.SemesterRequest;
import com.educationalproject.studentlms.service.AdminTermService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Create and edit academic years and semesters (lists are in AdminCatalogController). */
@RestController
@RequestMapping("/api/admin")
public class AdminTermController {

    private final AdminTermService terms;

    public AdminTermController(AdminTermService terms) {
        this.terms = terms;
    }

    @PostMapping("/academic-years")
    public ResponseEntity<Map<String, Object>> createYear(@RequestBody AcademicYearRequest request) {
        var year = terms.createAcademicYear(request);
        return ResponseEntity.ok(Map.of("id", year.getId(), "message", "Academic year created: " + year.getName()));
    }

    @PutMapping("/academic-years/{id}")
    public ResponseEntity<Map<String, Object>> updateYear(@PathVariable Integer id, @RequestBody AcademicYearRequest request) {
        var year = terms.updateAcademicYear(id, request);
        return ResponseEntity.ok(Map.of("id", year.getId(), "message", "Academic year updated: " + year.getName()));
    }

    @PostMapping("/semesters")
    public ResponseEntity<Map<String, Object>> createSemester(@RequestBody SemesterRequest request) {
        var semester = terms.createSemester(request);
        return ResponseEntity.ok(Map.of("id", semester.getId(), "message", "Semester created: " + semester.getName()));
    }

    @PutMapping("/semesters/{id}")
    public ResponseEntity<Map<String, Object>> updateSemester(@PathVariable Integer id, @RequestBody SemesterRequest request) {
        var semester = terms.updateSemester(id, request);
        return ResponseEntity.ok(Map.of("id", semester.getId(), "message", "Semester updated: " + semester.getName()));
    }

    @DeleteMapping("/semesters/{id}")
    public ResponseEntity<Map<String, Object>> deleteSemester(@PathVariable Integer id) {
        terms.deleteSemester(id);
        return ResponseEntity.ok(Map.of("message", "Semester deleted"));
    }
}
