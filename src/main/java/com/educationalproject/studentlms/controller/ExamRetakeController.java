package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.ExamRetakeViews.AllowRetakeRequest;
import com.educationalproject.studentlms.dto.ExamRetakeViews.RetakeScoreRequest;
import com.educationalproject.studentlms.dto.ExamRetakeViews.RetakeView;
import com.educationalproject.studentlms.service.ExamRetakeService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Taking only the final exam of a failed course again: staff allow it, the teacher grades it, the student sees it. */
@RestController
public class ExamRetakeController {

    private final ExamRetakeService retakes;

    public ExamRetakeController(ExamRetakeService retakes) {
        this.retakes = retakes;
    }

    @GetMapping("/api/admin/course-sections/{id}/exam-retakes")
    public List<RetakeView> ofSection(@PathVariable Integer id) {
        return retakes.ofSection(id);
    }

    @PostMapping("/api/admin/enrollments/{id}/exam-retake")
    public RetakeView allow(@PathVariable Integer id, @RequestBody AllowRetakeRequest request) {
        return retakes.allow(id, request);
    }

    @DeleteMapping("/api/admin/enrollments/{id}/exam-retake")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable Integer id) {
        retakes.cancel(id);
    }

    /** Admins only (see SecurityConfig), like reopening submitted grades. */
    @DeleteMapping("/api/admin/enrollments/{id}/exam-retake/score")
    public RetakeView removeScore(@PathVariable Integer id) {
        return retakes.removeScore(id);
    }

    @GetMapping("/api/teacher/sections/{id}/exam-retakes")
    public List<RetakeView> ofTaughtSection(@PathVariable Integer id, Authentication auth) {
        return retakes.ofTaughtSection(auth.getName(), id);
    }

    @PostMapping("/api/teacher/enrollments/{id}/exam-retake/score")
    public RetakeView score(@PathVariable Integer id, @RequestBody RetakeScoreRequest request, Authentication auth) {
        return retakes.score(auth.getName(), id, request.score());
    }

    @GetMapping("/api/student/exam-retakes")
    public List<RetakeView> mine(Authentication auth) {
        return retakes.mine(auth.getName());
    }
}
