package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.ChangeRoleRequest;
import com.educationalproject.studentlms.dto.UserAccountResponse;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The admin moving accounts between student, teacher and admin, against the configured MySQL database.
 * Every test runs in a transaction that is rolled back, so nothing is saved.
 */
@SpringBootTest
@Transactional
class RoleChangeDbTest {

    @Autowired RoleChangeService roles;
    @Autowired AdminAcademicService academic;
    @Autowired EntityManager em;

    DbFixture f;
    User admin;

    @BeforeEach
    void setUp() {
        f = new DbFixture(em);
        admin = f.user("Admin", User.Role.ADMIN);
        DbFixture.loginAs(admin);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static ChangeRoleRequest to(String role) {
        ChangeRoleRequest r = new ChangeRoleRequest();
        r.setRole(role);
        return r;
    }

    private UserAccountResponse change(User user, ChangeRoleRequest request) {
        return roles.changeRole(admin.getEmail(), user.getId(), request);
    }

    private long roleChangeEntries(User user) {
        return em.createQuery("select count(a) from AuditEntry a where a.action = 'ROLE_CHANGED' and a.subjectUserId = :id",
                Long.class).setParameter("id", user.getId()).getSingleResult();
    }

    private Teacher teacherOf(User user) {
        return em.createQuery("select t from Teacher t where t.user.id = :id", Teacher.class)
                .setParameter("id", user.getId()).getSingleResult();
    }

    @Test
    void studentBecomesTeacherWithANewTeacherRecordAndKeepsTheirStudentRecord() {
        Student student = f.student("Sam");
        User user = student.getUser();
        LocalDateTime before = user.getPasswordChangedAt();
        ChangeRoleRequest request = to("teacher");
        request.setDepartmentId(f.dept.getId());
        request.setAcademicTitle("Lecturer");

        UserAccountResponse result = change(user, request);
        f.flushAndClear();

        assertThat(result.getRole()).isEqualTo("TEACHER");
        User saved = em.find(User.class, user.getId());
        assertThat(saved.getRole()).isEqualTo(User.Role.TEACHER);
        assertThat(saved.getPasswordChangedAt()).as("sessions end").isNotNull().isNotEqualTo(before);
        assertThat(teacherOf(saved).getAcademicTitle()).isEqualTo("Lecturer");
        assertThat(em.find(Student.class, student.getId())).as("student record kept").isNotNull();
        assertThat(roleChangeEntries(user)).isEqualTo(1);
    }

    @Test
    void movingBackReusesTheOldRecordWithoutAskingForDetails() {
        Teacher teacher = f.teacher("Tia");
        User user = teacher.getUser();
        ChangeRoleRequest toAdmin = to("ADMIN");
        change(user, toAdmin);
        f.flushAndClear();

        change(em.find(User.class, user.getId()), to("TEACHER"));
        f.flushAndClear();

        assertThat(em.find(User.class, user.getId()).getRole()).isEqualTo(User.Role.TEACHER);
        assertThat(teacherOf(user).getId()).isEqualTo(teacher.getId());
        assertThat(roleChangeEntries(user)).isEqualTo(2);
    }

    @Test
    void aNewStudentRecordNeedsItsDetails() {
        User user = f.teacher("Ned").getUser();
        assertThatThrownBy(() -> change(user, to("STUDENT")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("specializationId");

        ChangeRoleRequest request = to("STUDENT");
        request.setSpecializationId(f.spec.getId());
        request.setAdmissionYear(2026);
        assertThatThrownBy(() -> change(user, request))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("universityNumber");

        request.setUniversityNumber("RC-" + f.tag);
        change(user, request);
        f.flushAndClear();
        Student student = em.createQuery("select s from Student s where s.user.id = :id", Student.class)
                .setParameter("id", user.getId()).getSingleResult();
        assertThat(student.getAdmissionYear()).isEqualTo(2026);
        assertThat(em.find(User.class, user.getId()).getUniversityNumber()).isEqualTo("RC-" + f.tag);
    }

    @Test
    void aStudentInAnUnfinishedSectionIsRefusedUntilGradesAreSubmitted() {
        Student student = f.student("Uma");
        CourseSection section = f.section(f.course("101"), "A");
        f.persist(new Enrollment(), e -> {
            e.setStudent(student);
            e.setCourseSection(section);
            e.setEnrollmentDate(LocalDate.of(2026, 9, 1));
            e.setStatus("ACTIVE");
        });
        ChangeRoleRequest request = to("ADMIN");

        assertThatThrownBy(() -> change(student.getUser(), request))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("enrolled in 1 section");
        assertThat(roleChangeEntries(student.getUser())).isZero();

        section.setGradesSubmittedAt(LocalDateTime.of(2027, 1, 20, 10, 0));
        f.flushAndClear();
        change(em.find(User.class, student.getUser().getId()), request);
        f.flushAndClear();
        assertThat(em.find(User.class, student.getUser().getId()).getRole()).isEqualTo(User.Role.ADMIN);
    }

    @Test
    void aTeacherOfAnUnfinishedSectionIsRefused() {
        Teacher teacher = f.teacher("Vic");
        CourseSection section = f.section(f.course("102"), "A");
        f.persist(new TeacherCourseSection(), t -> {
            t.setTeacher(teacher);
            t.setCourseSection(section);
            t.setRole("PRIMARY");
        });
        assertThatThrownBy(() -> change(teacher.getUser(), to("ADMIN")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("teaches 1 section");
    }

    @Test
    void aFormerTeacherIsNotListedForAssignment() {
        Teacher teacher = f.teacher("Wes");
        CourseSection section = f.section(f.course("103"), "A");
        change(teacher.getUser(), to("ADMIN"));
        f.flushAndClear();

        var request = new com.educationalproject.studentlms.dto.AssignTeacherRequest();
        request.setTeacherId(teacher.getId());
        request.setCourseSectionId(section.getId());
        assertThatThrownBy(() -> academic.assignTeacher(request))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("no longer a teacher");
    }

    @Test
    void anyoneCanBecomeARegistrarWithoutDetails() {
        User user = f.teacher("Reg").getUser();
        UserAccountResponse result = change(user, to("registrar"));
        f.flushAndClear();
        assertThat(result.getRole()).isEqualTo("REGISTRAR");
        assertThat(em.find(User.class, user.getId()).getRole()).isEqualTo(User.Role.REGISTRAR);
    }

    @Test
    void refusesOwnRoleSameRoleAndUnknownRole() {
        assertThatThrownBy(() -> change(admin, to("TEACHER")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("your own role");
        User student = f.student("Xan").getUser();
        assertThatThrownBy(() -> change(student, to("STUDENT")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("already a student");
        assertThatThrownBy(() -> change(student, to("DEAN")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("role must be one of");
        assertThatThrownBy(() -> change(student, to(null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("role is required");
    }
}
