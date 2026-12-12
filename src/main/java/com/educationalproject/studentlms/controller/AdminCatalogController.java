package com.educationalproject.studentlms.controller;

import org.springframework.web.bind.annotation.PathVariable;
import com.educationalproject.studentlms.dto.AdminViews.DashboardView;
import com.educationalproject.studentlms.dto.PageView;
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

    /** Accounts, by name; role (ADMIN, TEACHER, STUDENT) and q (name, email or university number) are optional. */
    @GetMapping("/users")
    public PageView<UserView> users(@RequestParam(required = false) String role,
                                    @RequestParam(required = false) String q,
                                    @RequestParam(required = false) Integer page,
                                    @RequestParam(required = false) Integer size) {
        return catalog.users(role, q, page, size);
    }

    /** Courses by code; q (code or name) is optional. */
    @GetMapping("/courses")
    public PageView<CourseView> courses(@RequestParam(required = false) String q,
                                        @RequestParam(required = false) Integer page,
                                        @RequestParam(required = false) Integer size) {
        return catalog.courses(q, page, size);
    }

    /** Sections, newest semester first; every filter is optional. */
    @GetMapping("/course-sections")
    public PageView<SectionView> sections(@RequestParam(required = false) Integer semesterId,
                                          @RequestParam(required = false) Integer courseId,
                                          @RequestParam(required = false) Integer teacherId,
                                          @RequestParam(required = false) String q,
                                          @RequestParam(required = false) Integer page,
                                          @RequestParam(required = false) Integer size) {
        return catalog.sections(semesterId, courseId, teacherId, q, page, size);
    }

    @GetMapping("/course-sections/{id}")
    public SectionView section(@PathVariable Integer id) {
        return catalog.section(id);
    }

    /** Counts and the sections that need attention, for one semester (all when none is given). */
    @GetMapping("/dashboard")
    public DashboardView dashboard(@RequestParam(required = false) Integer semesterId) {
        return catalog.dashboard(semesterId);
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
