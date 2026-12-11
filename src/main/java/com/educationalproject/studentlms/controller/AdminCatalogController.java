package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.AdminViews.AcademicYearView;
import com.educationalproject.studentlms.dto.AdminViews.BuildingView;
import com.educationalproject.studentlms.dto.AdminViews.ClassroomView;
import com.educationalproject.studentlms.dto.AdminViews.CourseView;
import com.educationalproject.studentlms.dto.AdminViews.DepartmentView;
import com.educationalproject.studentlms.dto.AdminViews.ScheduleView;
import com.educationalproject.studentlms.dto.AdminViews.SectionView;
import com.educationalproject.studentlms.dto.AdminViews.SemesterView;
import com.educationalproject.studentlms.dto.AdminViews.SpecializationView;
import com.educationalproject.studentlms.dto.AdminViews.UserView;
import com.educationalproject.studentlms.service.AdminCatalogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Admin lists of everything that can be created, with optional filters. */
@RestController
@RequestMapping("/api/admin")
public class AdminCatalogController {

    private final AdminCatalogService catalog;

    public AdminCatalogController(AdminCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/departments")
    public List<DepartmentView> departments() {
        return catalog.departments();
    }

    @GetMapping("/specializations")
    public List<SpecializationView> specializations() {
        return catalog.specializations();
    }

    @GetMapping("/semesters")
    public List<SemesterView> semesters() {
        return catalog.semesters();
    }

    @GetMapping("/academic-years")
    public List<AcademicYearView> academicYears() {
        return catalog.academicYears();
    }

    /** Every account; role (ADMIN, TEACHER, STUDENT) and q (name, email or university number) are optional. */
    @GetMapping("/users")
    public List<UserView> users(@RequestParam(required = false) String role,
                                @RequestParam(required = false) String q) {
        return catalog.users(role, q);
    }

    @GetMapping("/courses")
    public List<CourseView> courses() {
        return catalog.courses();
    }

    @GetMapping("/course-sections")
    public List<SectionView> sections(@RequestParam(required = false) Integer semesterId,
                                      @RequestParam(required = false) Integer courseId) {
        return catalog.sections(semesterId, courseId);
    }

    @GetMapping("/buildings")
    public List<BuildingView> buildings() {
        return catalog.buildings();
    }

    @GetMapping("/classrooms")
    public List<ClassroomView> classrooms(@RequestParam(required = false) Integer buildingId) {
        return catalog.classrooms(buildingId);
    }

    @GetMapping("/class-schedules")
    public List<ScheduleView> schedules(@RequestParam(required = false) Integer semesterId,
                                        @RequestParam(required = false) Integer courseSectionId,
                                        @RequestParam(required = false) Integer classroomId) {
        return catalog.schedules(semesterId, courseSectionId, classroomId);
    }
}
