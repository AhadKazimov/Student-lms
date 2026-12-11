package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.AssignTeacherRequest;
import com.educationalproject.studentlms.dto.BuildingRequest;
import com.educationalproject.studentlms.dto.ClassScheduleRequest;
import com.educationalproject.studentlms.dto.ClassroomRequest;
import com.educationalproject.studentlms.dto.CourseRequest;
import com.educationalproject.studentlms.dto.CourseSectionRequest;
import com.educationalproject.studentlms.service.AdminAcademicService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminAcademicController {

    private final AdminAcademicService service;

    public AdminAcademicController(AdminAcademicService service) {
        this.service = service;
    }

    @PostMapping("/courses")
    public ResponseEntity<String> createCourse(@RequestBody CourseRequest request) {
        return ResponseEntity.ok("Course created with ID: " + service.createCourse(request));
    }

    @PostMapping("/course-sections")
    public ResponseEntity<String> createCourseSection(@RequestBody CourseSectionRequest request) {
        return ResponseEntity.ok("Course section created with ID: " + service.createCourseSection(request));
    }

    @PostMapping("/assign-teacher")
    public ResponseEntity<String> assignTeacher(@RequestBody AssignTeacherRequest request) {
        Integer teacherId = service.assignTeacher(request);
        return ResponseEntity.ok("Teacher " + teacherId + " assigned to section " + request.getCourseSectionId());
    }

    @PostMapping("/buildings")
    public ResponseEntity<String> createBuilding(@RequestBody BuildingRequest request) {
        return ResponseEntity.ok("Building created with ID: " + service.createBuilding(request));
    }

    @PostMapping("/classrooms")
    public ResponseEntity<String> createClassroom(@RequestBody ClassroomRequest request) {
        return ResponseEntity.ok("Classroom created with ID: " + service.createClassroom(request));
    }

    @PostMapping("/class-schedules")
    public ResponseEntity<String> createClassSchedule(@RequestBody ClassScheduleRequest request) {
        return ResponseEntity.ok("Class schedule created with ID: " + service.createClassSchedule(request));
    }
}
