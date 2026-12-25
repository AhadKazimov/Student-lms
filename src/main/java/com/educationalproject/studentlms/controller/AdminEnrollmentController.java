package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.AdminViews.FailedPrerequisiteView;
import com.educationalproject.studentlms.dto.EnrollmentResponse;
import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.dto.StudentViews.MyEnrollment;
import com.educationalproject.studentlms.service.PrerequisiteService;
import com.educationalproject.studentlms.service.StudentCourseService;
import com.educationalproject.studentlms.service.StudentEnrollmentService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Admins and registrars put a student into a section, and see which sections a student is in. */
@RestController
@RequestMapping("/api/admin")
public class AdminEnrollmentController {

    private final StudentEnrollmentService enrollments;
    private final StudentCourseService courses;
    private final PrerequisiteService prerequisites;

    public AdminEnrollmentController(StudentEnrollmentService enrollments, StudentCourseService courses,
                                     PrerequisiteService prerequisites) {
        this.prerequisites = prerequisites;
        this.enrollments = enrollments;
        this.courses = courses;
    }

    /** anyway: enroll although it breaks the credit limit, repeats a passed course or lacks a prerequisite (first answered with a warning). */
    public record EnrollStudentRequest(Integer studentId, Boolean anyway) {
    }

    @PostMapping("/course-sections/{sectionId}/enrollments")
    public EnrollmentResponse enroll(@PathVariable Integer sectionId, @RequestBody EnrollStudentRequest request) {
        return enrollments.enrollByStaff(request.studentId(), sectionId, Boolean.TRUE.equals(request.anyway()));
    }

    /** Every section the student is or was in, newest semester first. */
    @GetMapping("/students/{id}/enrollments")
    public List<MyEnrollment> enrollmentsOf(@PathVariable Integer id) {
        return courses.enrollmentsOf(id);
    }

    /** Students in a course who failed or left one it requires. */
    @GetMapping("/enrollments/failed-prerequisites")
    public PageView<FailedPrerequisiteView> failedPrerequisites(@RequestParam(required = false) Integer page,
                                                                @RequestParam(required = false) Integer size) {
        return prerequisites.failed(page, size);
    }

    /** They may stay in the course; takes them off that list. */
    @PostMapping("/enrollments/{id}/waive-prerequisites")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void waivePrerequisites(@PathVariable Integer id) {
        prerequisites.waive(id);
    }
}
