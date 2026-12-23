package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.EnrollmentResponse;
import com.educationalproject.studentlms.dto.StudentViews.MyEnrollment;
import com.educationalproject.studentlms.service.StudentCourseService;
import com.educationalproject.studentlms.service.StudentEnrollmentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Admins and registrars put a student into a section, and see which sections a student is in. */
@RestController
@RequestMapping("/api/admin")
public class AdminEnrollmentController {

    private final StudentEnrollmentService enrollments;
    private final StudentCourseService courses;

    public AdminEnrollmentController(StudentEnrollmentService enrollments, StudentCourseService courses) {
        this.enrollments = enrollments;
        this.courses = courses;
    }

    public record EnrollStudentRequest(Integer studentId) {
    }

    @PostMapping("/course-sections/{sectionId}/enrollments")
    public EnrollmentResponse enroll(@PathVariable Integer sectionId, @RequestBody EnrollStudentRequest request) {
        return enrollments.enrollByStaff(request.studentId(), sectionId);
    }

    /** Every section the student is or was in, newest semester first. */
    @GetMapping("/students/{id}/enrollments")
    public List<MyEnrollment> enrollmentsOf(@PathVariable Integer id) {
        return courses.enrollmentsOf(id);
    }
}
