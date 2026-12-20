package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.EnrollRequest;
import com.educationalproject.studentlms.dto.EnrollmentResponse;
import com.educationalproject.studentlms.dto.MaterialResponse;
import com.educationalproject.studentlms.service.StudentEnrollmentService;
import com.educationalproject.studentlms.service.WaitlistService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/student")
public class StudentEnrollmentController {

    private final StudentEnrollmentService studentEnrollmentService;
    private final WaitlistService waitlist;

    public StudentEnrollmentController(StudentEnrollmentService studentEnrollmentService, WaitlistService waitlist) {
        this.studentEnrollmentService = studentEnrollmentService;
        this.waitlist = waitlist;
    }

    @PostMapping("/enroll")
    public ResponseEntity<EnrollmentResponse> enroll(@RequestBody EnrollRequest request, Authentication authentication) {
        EnrollmentResponse response = studentEnrollmentService.enroll(authentication.getName(), request);
        return ResponseEntity.ok(response);
    }

    /** Joins the waitlist of a full section; returns the place in line (1 is next). */
    @PostMapping("/waitlist")
    public WaitlistService.Place joinWaitlist(@RequestBody EnrollRequest request, Authentication authentication) {
        return waitlist.join(authentication.getName(), request.getCourseSectionId());
    }

    /** The waitlists the student is in, with their place in each. */
    @GetMapping("/waitlist")
    public java.util.List<WaitlistService.MyWaitlist> myWaitlists(Authentication authentication) {
        return waitlist.mine(authentication.getName());
    }

    @DeleteMapping("/waitlist/{courseSectionId}")
    public ResponseEntity<Void> leaveWaitlist(@PathVariable Integer courseSectionId, Authentication authentication) {
        waitlist.leave(authentication.getName(), courseSectionId);
        return ResponseEntity.noContent().build();
    }

    /** The student drops the course themselves, until the drop deadline. */
    @PostMapping("/drop")
    public ResponseEntity<Void> drop(@RequestBody EnrollRequest request, Authentication authentication) {
        studentEnrollmentService.drop(authentication.getName(), request.getCourseSectionId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/materials/{courseSectionId}")
    public ResponseEntity<List<MaterialResponse>> getMaterials(@PathVariable Integer courseSectionId, Authentication authentication) {
        List<MaterialResponse> materials = studentEnrollmentService.getMaterialsForSection(authentication.getName(), courseSectionId);
        return ResponseEntity.ok(materials);
    }
}