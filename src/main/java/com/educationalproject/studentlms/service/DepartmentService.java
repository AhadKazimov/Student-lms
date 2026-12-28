package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.DepartmentRequest;
import com.educationalproject.studentlms.dto.SpecializationRequest;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.repository.CourseRepository;
import com.educationalproject.studentlms.repository.DepartmentRepository;
import com.educationalproject.studentlms.repository.ElectiveListRepository;
import com.educationalproject.studentlms.repository.SpecializationRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.StudyPlanItemRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.util.Versions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

/**
 * Departments and the specializations (programs) in them. Courses, teachers, students and study plans belong to
 * these, so neither can be deleted while anything uses it: the database would delete a department's
 * specializations, and a specialization's study plan, along with it.
 */
@Service
public class DepartmentService {

    private final DepartmentRepository departments;
    private final SpecializationRepository specializations;
    private final CourseRepository courses;
    private final TeacherRepository teachers;
    private final StudentRepository students;
    private final StudyPlanItemRepository planItems;
    private final ElectiveListRepository electiveLists;
    private final AuditService audit;

    public DepartmentService(DepartmentRepository departments, SpecializationRepository specializations,
                             CourseRepository courses, TeacherRepository teachers, StudentRepository students,
                             StudyPlanItemRepository planItems, ElectiveListRepository electiveLists,
                             AuditService audit) {
        this.departments = departments;
        this.specializations = specializations;
        this.courses = courses;
        this.teachers = teachers;
        this.students = students;
        this.planItems = planItems;
        this.electiveLists = electiveLists;
        this.audit = audit;
    }

    @Transactional
    public Integer createDepartment(DepartmentRequest request) {
        Department department = new Department();
        fill(department, request);
        return departments.save(department).getId();
    }

    @Transactional
    public void updateDepartment(Integer id, DepartmentRequest request) {
        Department department = department(id);
        Versions.check(department.getVersion(), request.getVersion());
        var before = describe(department);
        fill(department, request);
        departments.save(department);
        recordChange("DEPARTMENT_CHANGED", "department", id, before, describe(department));
    }

    /** Only a department with no courses, specializations or teachers. */
    @Transactional
    public void deleteDepartment(Integer id) {
        Department department = department(id);
        String name = department.getName();
        if (specializations.existsByDepartmentId(id)) {
            throw new IllegalStateException("Department " + name + " has specializations; delete or move them first");
        }
        if (courses.existsByDepartmentId(id)) {
            throw new IllegalStateException("Department " + name + " has courses; delete or move them first");
        }
        if (teachers.existsByDepartmentId(id)) {
            throw new IllegalStateException("Department " + name + " has teachers, so it cannot be deleted");
        }
        audit.record(event("DEPARTMENT_DELETED", "department", id).before(describe(department)));
        departments.delete(department);
    }

    @Transactional
    public Integer createSpecialization(SpecializationRequest request) {
        Specialization specialization = new Specialization();
        fill(specialization, request);
        return specializations.save(specialization).getId();
    }

    @Transactional
    public void updateSpecialization(Integer id, SpecializationRequest request) {
        Specialization specialization = specialization(id);
        Versions.check(specialization.getVersion(), request.getVersion());
        var before = describe(specialization);
        fill(specialization, request);
        specializations.save(specialization);
        recordChange("SPECIALIZATION_CHANGED", "specialization", id, before, describe(specialization));
    }

    /** Only a specialization with no students, teachers or study plan. */
    @Transactional
    public void deleteSpecialization(Integer id) {
        Specialization specialization = specialization(id);
        String name = specialization.getName();
        if (students.existsBySpecializationId(id)) {
            throw new IllegalStateException("Specialization " + name + " has students, so it cannot be deleted");
        }
        if (teachers.existsBySpecializationId(id)) {
            throw new IllegalStateException("Specialization " + name + " has teachers, so it cannot be deleted");
        }
        if (planItems.existsBySpecializationId(id) || electiveLists.existsBySpecializationId(id)) {
            throw new IllegalStateException("Specialization " + name + " has a study plan; empty the plan and its elective lists first");
        }
        audit.record(event("SPECIALIZATION_DELETED", "specialization", id).before(describe(specialization)));
        specializations.delete(specialization);
    }

    private void fill(Department department, DepartmentRequest request) {
        String code = InputValidation.requireText(request.getCode(), "code", 20).toUpperCase(java.util.Locale.ROOT);
        String name = InputValidation.requireText(request.getName(), "name", 150);
        departments.findByCodeIgnoreCase(code).filter(d -> !d.getId().equals(department.getId())).ifPresent(d -> {
            throw new IllegalStateException("A department with code " + code + " already exists");
        });
        department.setCode(code);
        department.setName(name);
    }

    private void fill(Specialization specialization, SpecializationRequest request) {
        InputValidation.requireValue(request.getDepartmentId(), "departmentId");
        String code = InputValidation.requireText(request.getCode(), "code", 30).toUpperCase(java.util.Locale.ROOT);
        String name = InputValidation.requireText(request.getName(), "name", 150);
        Department department = department(request.getDepartmentId());
        specializations.findByCodeIgnoreCase(code).filter(s -> !s.getId().equals(specialization.getId())).ifPresent(s -> {
            throw new IllegalStateException("A specialization with code " + code + " already exists");
        });
        specialization.setDepartment(department);
        specialization.setCode(code);
        specialization.setName(name);
    }

    private void recordChange(String action, String type, Integer id, Map<String, Object> before, Map<String, Object> after) {
        if (AuditService.differs(before, after)) {
            audit.record(event(action, type, id).before(before).after(after));
        }
    }

    private static Map<String, Object> describe(Department d) {
        return values("code", d.getCode(), "name", d.getName());
    }

    private static Map<String, Object> describe(Specialization s) {
        return values("code", s.getCode(), "name", s.getName(), "department", s.getDepartment().getName());
    }

    private Department department(Integer id) {
        return departments.findById(id).orElseThrow(() -> new IllegalArgumentException("Department not found: " + id));
    }

    private Specialization specialization(Integer id) {
        return specializations.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Specialization not found: " + id));
    }
}
