package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.StudyPlanViews.AddCourse;
import com.educationalproject.studentlms.dto.StudyPlanViews.AddItem;
import com.educationalproject.studentlms.dto.StudyPlanViews.AddList;
import com.educationalproject.studentlms.dto.StudyPlanViews.Program;
import com.educationalproject.studentlms.dto.StudyPlanViews.StudyPlan;
import com.educationalproject.studentlms.service.StudyPlanAdminService;
import com.educationalproject.studentlms.service.StudyPlanService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Study plans: a student's own, and for admins and registrars every program's, to edit. */
@RestController
@RequestMapping("/api")
public class StudyPlanController {

    private final StudyPlanService plans;
    private final StudyPlanAdminService admin;

    public StudyPlanController(StudyPlanService plans, StudyPlanAdminService admin) {
        this.plans = plans;
        this.admin = admin;
    }

    @GetMapping("/student/study-plan")
    public StudyPlan mine(Authentication authentication) {
        return plans.ofStudent(authentication.getName());
    }

    @GetMapping("/admin/students/{id}/study-plan")
    public StudyPlan ofStudent(@PathVariable Integer id) {
        return plans.ofStudent(id);
    }

    @GetMapping("/admin/study-plans")
    public List<Program> programs() {
        return admin.programs();
    }

    @GetMapping("/admin/study-plans/{programId}")
    public StudyPlan plan(@PathVariable Integer programId) {
        return admin.plan(programId);
    }

    @PostMapping("/admin/study-plans/{programId}/items")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addItem(@PathVariable Integer programId, @RequestBody AddItem request) {
        admin.addItem(programId, request);
    }

    @DeleteMapping("/admin/study-plan-items/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeItem(@PathVariable Integer id) {
        admin.removeItem(id);
    }

    @PostMapping("/admin/study-plans/{programId}/lists")
    public Map<String, Integer> addList(@PathVariable Integer programId, @RequestBody AddList request) {
        return Map.of("id", admin.addList(programId, request.name()));
    }

    @DeleteMapping("/admin/elective-lists/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeList(@PathVariable Integer id) {
        admin.removeList(id);
    }

    @PostMapping("/admin/elective-lists/{id}/courses")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addToList(@PathVariable Integer id, @RequestBody AddCourse request) {
        admin.addToList(id, request.courseId());
    }

    @DeleteMapping("/admin/elective-lists/{id}/courses/{courseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFromList(@PathVariable Integer id, @PathVariable Integer courseId) {
        admin.removeFromList(id, courseId);
    }
}
