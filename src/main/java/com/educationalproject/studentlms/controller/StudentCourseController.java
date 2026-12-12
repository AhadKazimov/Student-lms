package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.dto.StudentViews.MyAssessment;
import com.educationalproject.studentlms.dto.StudentViews.MyEnrollment;
import com.educationalproject.studentlms.dto.StudentViews.OpenSection;
import com.educationalproject.studentlms.service.StudentCourseService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/student")
public class StudentCourseController {

    private final StudentCourseService service;

    public StudentCourseController(StudentCourseService service) {
        this.service = service;
    }

    /** Every section the student is or was enrolled in, with status and final grade. */
    @GetMapping("/enrollments")
    public List<MyEnrollment> enrollments(Authentication authentication) {
        return service.myEnrollments(authentication.getName());
    }

    /** Sections open for enrollment, with teachers, class times and seats left; q matches the course code or name. */
    @GetMapping("/sections/open")
    public PageView<OpenSection> openSections(@RequestParam(required = false) Integer semesterId,
                                              @RequestParam(required = false) String q,
                                              @RequestParam(required = false) Integer page,
                                              @RequestParam(required = false) Integer size,
                                              Authentication authentication) {
        return service.openSections(authentication.getName(), semesterId, q, page, size);
    }

    /** A section's assessments with the student's own submissions. */
    @GetMapping("/assessments/{courseSectionId}")
    public List<MyAssessment> assessments(@PathVariable Integer courseSectionId, Authentication authentication) {
        return service.myAssessments(authentication.getName(), courseSectionId);
    }
}
