package com.educationalproject.studentlms.controller;

import org.springframework.web.bind.annotation.RequestParam;
import com.educationalproject.studentlms.dto.AssignTeacherRequest;
import com.educationalproject.studentlms.dto.BuildingRequest;
import com.educationalproject.studentlms.dto.ClassScheduleRequest;
import com.educationalproject.studentlms.dto.ClassroomRequest;
import com.educationalproject.studentlms.dto.CourseRequest;
import com.educationalproject.studentlms.dto.CourseSectionRequest;
import com.educationalproject.studentlms.dto.AdminViews.EnrollmentView;
import com.educationalproject.studentlms.dto.UpdateSectionRequest;
import com.educationalproject.studentlms.service.AdminAcademicService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminAcademicController {

    private final AdminAcademicService service;
    private final com.educationalproject.studentlms.service.WaitlistService waitlist;

    public AdminAcademicController(AdminAcademicService service,
                                   com.educationalproject.studentlms.service.WaitlistService waitlist) {
        this.service = service;
        this.waitlist = waitlist;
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

    // ---------- edit and delete ----------

    @PutMapping("/courses/{id}")
    public ResponseEntity<Map<String, String>> updateCourse(@PathVariable Integer id, @RequestBody CourseRequest request) {
        service.updateCourse(id, request);
        return done("Course " + id + " updated");
    }

    @DeleteMapping("/courses/{id}")
    public ResponseEntity<Map<String, String>> deleteCourse(@PathVariable Integer id) {
        service.deleteCourse(id);
        return done("Course " + id + " deleted");
    }

    @PutMapping("/course-sections/{id}")
    public ResponseEntity<Map<String, String>> updateSection(@PathVariable Integer id,
                                                             @RequestBody UpdateSectionRequest request) {
        service.updateSection(id, request);
        return done("Course section " + id + " updated");
    }

    @DeleteMapping("/course-sections/{id}")
    public ResponseEntity<Map<String, String>> deleteSection(@PathVariable Integer id) {
        service.deleteSection(id);
        return done("Course section " + id + " deleted");
    }

    @DeleteMapping("/course-sections/{sectionId}/teachers/{teacherId}")
    public ResponseEntity<Map<String, String>> unassignTeacher(@PathVariable Integer sectionId,
                                                               @PathVariable Integer teacherId) {
        service.unassignTeacher(sectionId, teacherId);
        return done("Teacher " + teacherId + " removed from section " + sectionId);
    }

    /** A section's enrollments (every status), by student name. */
    /** The section's waitlist, first in line first. */
    @GetMapping("/course-sections/{id}/waitlist")
    public List<com.educationalproject.studentlms.service.WaitlistService.Waiting> waitlist(@PathVariable Integer id) {
        return waitlist.queueOf(id);
    }

    /** Takes a student off the section's waitlist. */
    @DeleteMapping("/course-sections/{id}/waitlist/{studentId}")
    public ResponseEntity<Void> removeFromWaitlist(@PathVariable Integer id, @PathVariable Integer studentId) {
        waitlist.remove(id, studentId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/course-sections/{id}/enrollments")
    public com.educationalproject.studentlms.dto.PageView<EnrollmentView> sectionEnrollments(
            @PathVariable Integer id,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return service.sectionEnrollments(id, page, size);
    }

    @PostMapping("/enrollments/{id}/drop")
    public ResponseEntity<Map<String, String>> dropEnrollment(@PathVariable Integer id) {
        service.dropEnrollment(id);
        return done("Enrollment " + id + " dropped");
    }

    @PostMapping("/enrollments/{id}/reinstate")
    public ResponseEntity<Map<String, String>> reinstateEnrollment(@PathVariable Integer id,
                                                                   @RequestParam(defaultValue = "false") boolean anyway) {
        service.reinstateEnrollment(id, anyway);
        return done("Enrollment " + id + " reinstated");
    }

    @PutMapping("/buildings/{id}")
    public ResponseEntity<Map<String, String>> updateBuilding(@PathVariable Integer id, @RequestBody BuildingRequest request) {
        service.updateBuilding(id, request);
        return done("Building " + id + " updated");
    }

    @DeleteMapping("/buildings/{id}")
    public ResponseEntity<Map<String, String>> deleteBuilding(@PathVariable Integer id) {
        service.deleteBuilding(id);
        return done("Building " + id + " deleted");
    }

    @PutMapping("/classrooms/{id}")
    public ResponseEntity<Map<String, String>> updateClassroom(@PathVariable Integer id,
                                                               @RequestBody ClassroomRequest request) {
        service.updateClassroom(id, request);
        return done("Classroom " + id + " updated");
    }

    @DeleteMapping("/classrooms/{id}")
    public ResponseEntity<Map<String, String>> deleteClassroom(@PathVariable Integer id) {
        service.deleteClassroom(id);
        return done("Classroom " + id + " deleted");
    }

    @PutMapping("/class-schedules/{id}")
    public ResponseEntity<Map<String, String>> updateClassSchedule(@PathVariable Integer id,
                                                                   @RequestBody ClassScheduleRequest request) {
        service.updateClassSchedule(id, request);
        return done("Class schedule " + id + " updated");
    }

    @DeleteMapping("/class-schedules/{id}")
    public ResponseEntity<Map<String, String>> deleteClassSchedule(@PathVariable Integer id) {
        service.deleteClassSchedule(id);
        return done("Class schedule " + id + " deleted");
    }

    private static ResponseEntity<Map<String, String>> done(String message) {
        return ResponseEntity.ok(Map.of("message", message));
    }
}
