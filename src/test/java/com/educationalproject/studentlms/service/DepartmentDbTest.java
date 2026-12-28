package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.DepartmentRequest;
import com.educationalproject.studentlms.dto.SpecializationRequest;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.ElectiveList;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AuditEntryRepository;
import com.educationalproject.studentlms.util.StaleVersionException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Departments and specializations against the real MySQL database, in a transaction that is rolled back. */
@SpringBootTest
@Transactional
class DepartmentDbTest {

    @Autowired DepartmentService service;
    @Autowired AuditEntryRepository auditRows;
    @Autowired EntityManager em;

    DbFixture f;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        DbFixture.loginAs(f.user("Admin", User.Role.ADMIN));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createsADepartmentWithASpecialization() {
        Integer dept = service.createDepartment(department(" law" + f.tag + " ", " Law ", null));
        Integer spec = service.createSpecialization(specialization(dept, "il" + f.tag, "International Law", null));
        f.flushAndClear();

        assertThat(em.find(Department.class, dept).getCode()).isEqualTo(("LAW" + f.tag).toUpperCase());
        assertThat(em.find(Department.class, dept).getName()).isEqualTo("Law");
        assertThat(em.find(Specialization.class, spec).getDepartment().getId()).isEqualTo(dept);
    }

    @Test
    void aCodeIsUsedOnceButARecordKeepsItsOwn() {
        String taken = f.dept.getCode();
        assertThatThrownBy(() -> service.createDepartment(department(taken.toLowerCase(), "Other", null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("A department with code " + taken.toUpperCase() + " already exists");
        Integer spec = service.createSpecialization(specialization(f.dept.getId(), "S1" + f.tag, "One", null));
        assertThatThrownBy(() -> service.createSpecialization(specialization(f.dept.getId(), "s1" + f.tag, "Two", null)))
                .hasMessage("A specialization with code " + ("S1" + f.tag).toUpperCase() + " already exists");

        service.updateDepartment(f.dept.getId(), department(taken, "Renamed", 0));
        service.updateSpecialization(spec, specialization(f.dept.getId(), "S1" + f.tag, "First", 0));
        f.flushAndClear();
        assertThat(em.find(Department.class, f.dept.getId()).getName()).isEqualTo("Renamed");
        assertThat(em.find(Specialization.class, spec).getName()).isEqualTo("First");
    }

    @Test
    void codeAndNameAreRequiredAndTheDepartmentMustExist() {
        assertThatThrownBy(() -> service.createDepartment(department(" ", "Law", null))).hasMessage("code is required");
        assertThatThrownBy(() -> service.createDepartment(department("L" + f.tag, null, null))).hasMessage("name is required");
        assertThatThrownBy(() -> service.createSpecialization(specialization(null, "X", "X", null)))
                .hasMessage("departmentId is required");
        assertThatThrownBy(() -> service.createSpecialization(specialization(-1, "X", "X", null)))
                .hasMessage("Department not found: -1");
    }

    @Test
    void anEditFromAnOlderVersionIsRefused() {
        assertThatThrownBy(() -> service.updateDepartment(f.dept.getId(), department("X", "X", -1)))
                .isInstanceOf(StaleVersionException.class);
        assertThatThrownBy(() -> service.updateSpecialization(f.spec.getId(), specialization(f.dept.getId(), "X", "X", -1)))
                .isInstanceOf(StaleVersionException.class);
    }

    @Test
    void aDepartmentInUseCannotBeDeleted() {
        String name = "Department " + f.dept.getName();
        assertThatThrownBy(() -> service.deleteDepartment(f.dept.getId()))
                .hasMessage(name + " has specializations; delete or move them first");

        Integer other = service.createDepartment(department("O" + f.tag, "Other", null));
        service.updateSpecialization(f.spec.getId(), specialization(other, "M" + f.tag, "Moved", 0));
        var course = f.course("1");
        assertThatThrownBy(() -> service.deleteDepartment(f.dept.getId()))
                .hasMessage(name + " has courses; delete or move them first");

        em.remove(course);
        f.teacher("Teacher");
        assertThatThrownBy(() -> service.deleteDepartment(f.dept.getId()))
                .hasMessage(name + " has teachers, so it cannot be deleted");
    }

    @Test
    void aSpecializationInUseCannotBeDeleted() {
        String name = "Specialization " + f.spec.getName();
        var student = f.student("Student");
        assertThatThrownBy(() -> service.deleteSpecialization(f.spec.getId()))
                .hasMessage(name + " has students, so it cannot be deleted");

        em.remove(student);
        var teacher = f.teacher("Teacher");
        teacher.setSpecialization(f.spec);
        assertThatThrownBy(() -> service.deleteSpecialization(f.spec.getId()))
                .hasMessage(name + " has teachers, so it cannot be deleted");

        teacher.setSpecialization(null);
        f.persist(new ElectiveList(), l -> { l.setSpecialization(f.spec); l.setName("Humanity"); });
        assertThatThrownBy(() -> service.deleteSpecialization(f.spec.getId()))
                .hasMessage(name + " has a study plan; empty the plan and its elective lists first");
    }

    @Test
    void changesAndDeletesAreInTheAuditLogOnce() {
        Integer dept = service.createDepartment(department("A" + f.tag, "Law", null));
        Integer spec = service.createSpecialization(specialization(dept, "B" + f.tag, "Tax", null));
        em.flush();
        long before = auditRows.count();

        service.updateSpecialization(spec, specialization(dept, "B" + f.tag, "Tax Law", 0));
        assertLast("SPECIALIZATION_CHANGED", before + 1);
        service.updateDepartment(dept, department("A" + f.tag, "Law", 0));
        assertThat(auditRows.count()).as("nothing changed, nothing logged").isEqualTo(before + 1);
        service.updateDepartment(dept, department("A" + f.tag, "Law School", 0));
        assertLast("DEPARTMENT_CHANGED", before + 2);
        service.deleteSpecialization(spec);
        assertLast("SPECIALIZATION_DELETED", before + 3);
        service.deleteDepartment(dept);
        assertLast("DEPARTMENT_DELETED", before + 4);
        assertThat(em.find(Department.class, dept)).isNull();
    }

    private void assertLast(String action, long rows) {
        em.flush();
        assertThat(auditRows.count()).isEqualTo(rows);
        assertThat(auditRows.findAll(Sort.by(Sort.Direction.DESC, "id")).get(0).getAction()).isEqualTo(action);
    }

    private static DepartmentRequest department(String code, String name, Integer version) {
        DepartmentRequest r = new DepartmentRequest();
        r.setCode(code);
        r.setName(name);
        r.setVersion(version);
        return r;
    }

    private static SpecializationRequest specialization(Integer departmentId, String code, String name, Integer version) {
        SpecializationRequest r = new SpecializationRequest();
        r.setDepartmentId(departmentId);
        r.setCode(code);
        r.setName(name);
        r.setVersion(version);
        return r;
    }
}
