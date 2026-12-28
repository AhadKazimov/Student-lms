package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.DepartmentRequest;
import com.educationalproject.studentlms.dto.SpecializationRequest;
import com.educationalproject.studentlms.service.DepartmentService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Creating and editing departments and specializations; the lists are in AdminCatalogController. */
@RestController
@RequestMapping("/api/admin")
public class DepartmentController {

    private final DepartmentService service;

    public DepartmentController(DepartmentService service) {
        this.service = service;
    }

    @PostMapping("/departments")
    public Map<String, Integer> createDepartment(@RequestBody DepartmentRequest request) {
        return Map.of("id", service.createDepartment(request));
    }

    @PutMapping("/departments/{id}")
    public Map<String, String> updateDepartment(@PathVariable Integer id, @RequestBody DepartmentRequest request) {
        service.updateDepartment(id, request);
        return Map.of("message", "Department " + id + " updated");
    }

    @DeleteMapping("/departments/{id}")
    public Map<String, String> deleteDepartment(@PathVariable Integer id) {
        service.deleteDepartment(id);
        return Map.of("message", "Department " + id + " deleted");
    }

    @PostMapping("/specializations")
    public Map<String, Integer> createSpecialization(@RequestBody SpecializationRequest request) {
        return Map.of("id", service.createSpecialization(request));
    }

    @PutMapping("/specializations/{id}")
    public Map<String, String> updateSpecialization(@PathVariable Integer id, @RequestBody SpecializationRequest request) {
        service.updateSpecialization(id, request);
        return Map.of("message", "Specialization " + id + " updated");
    }

    @DeleteMapping("/specializations/{id}")
    public Map<String, String> deleteSpecialization(@PathVariable Integer id) {
        service.deleteSpecialization(id);
        return Map.of("message", "Specialization " + id + " deleted");
    }
}
