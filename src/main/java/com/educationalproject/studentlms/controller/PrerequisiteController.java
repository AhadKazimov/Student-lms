package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.AdminViews.PrerequisiteView;
import com.educationalproject.studentlms.dto.StudyPlanViews.AddCourse;
import com.educationalproject.studentlms.service.PrerequisiteService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The courses to pass before a course, for admins and registrars to set. */
@RestController
@RequestMapping("/api/admin/courses/{id}/prerequisites")
public class PrerequisiteController {

    private final PrerequisiteService prerequisites;

    public PrerequisiteController(PrerequisiteService prerequisites) {
        this.prerequisites = prerequisites;
    }

    @GetMapping
    public List<PrerequisiteView> list(@PathVariable Integer id) {
        return prerequisites.of(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(@PathVariable Integer id, @RequestBody AddCourse request) {
        prerequisites.add(id, request.courseId());
    }

    @DeleteMapping("/{prerequisiteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Integer id, @PathVariable Integer prerequisiteId) {
        prerequisites.remove(id, prerequisiteId);
    }
}
