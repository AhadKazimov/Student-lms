package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.security.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * What a registrar may and may not do, over HTTP through the real security rules, against the configured MySQL
 * database. Everything runs in one test transaction that is rolled back, so nothing is left behind.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RegistrarAccessTest {

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtService jwt;

    DbFixture f;
    User registrar;
    User admin;
    User otherRegistrar;
    Student student;
    Teacher teacher;
    CourseSection section;
    String token;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        registrar = f.user("Registrar", User.Role.REGISTRAR);
        otherRegistrar = f.user("Other", User.Role.REGISTRAR);
        admin = f.user("Admin", User.Role.ADMIN);
        student = f.student("Student");
        teacher = f.teacher("Teacher");
        section = f.section(f.course("101"), "A");
        f.flushAndClear();
        token = jwt.generateToken(registrar.getEmail(), "REGISTRAR", null);
    }

    private int status(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token)).andReturn().getResponse().getStatus();
    }

    private int send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return status(request.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void doesTheOfficeWork() throws Exception {
        assertThat(status(get("/api/admin/users"))).isEqualTo(200);
        assertThat(status(get("/api/admin/courses"))).isEqualTo(200);
        assertThat(send(post("/api/admin/departments"), "{\"code\": \"L%s\", \"name\": \"Law\"}".formatted(f.tag))).isEqualTo(200);
        assertThat(status(delete("/api/admin/specializations/" + f.spec.getId()))).as("it has students").isEqualTo(409);
        assertThat(status(get("/api/admin/course-sections"))).isEqualTo(200);
        assertThat(status(get("/api/admin/class-schedules"))).isEqualTo(200);
        assertThat(status(get("/api/admin/semesters"))).isEqualTo(200);
        assertThat(status(get("/api/admin/teachers"))).isEqualTo(200);
        assertThat(status(get("/api/admin/email/counts"))).isEqualTo(200);
        assertThat(status(get("/api/admin/students/" + student.getId() + "/transcript"))).isEqualTo(200);
        assertThat(status(get("/api/admin/course-sections/" + section.getId() + "/enrollments"))).isEqualTo(200);
        assertThat(status(get("/api/admin/students/" + student.getId() + "/enrollments"))).isEqualTo(200);
        assertThat(send(post("/api/admin/course-sections/" + f.section(f.course("NEW"), "A").getId() + "/enrollments"),
                "{\"studentId\": %d}".formatted(student.getId()))).isEqualTo(200);
        assertThat(send(post("/api/admin/courses"), """
                {"departmentId": %d, "courseCode": "R%s", "courseName": "Registrar course", "credits": 3}
                """.formatted(f.dept.getId(), f.tag))).isEqualTo(200);
    }

    @Test
    void managesStudentAndTeacherAccountsOnly() throws Exception {
        assertThat(status(post("/api/admin/users/" + student.getUser().getId() + "/reset-code"))).isEqualTo(200);
        assertThat(status(post("/api/admin/users/" + teacher.getUser().getId() + "/deactivate"))).isEqualTo(200);

        assertThat(status(post("/api/admin/users/" + admin.getId() + "/reset-code"))).isEqualTo(403);
        assertThat(status(post("/api/admin/users/" + admin.getId() + "/deactivate"))).isEqualTo(403);
        assertThat(status(post("/api/admin/users/" + otherRegistrar.getId() + "/deactivate"))).isEqualTo(403);
        f.flushAndClear();
        assertThat(em.find(User.class, admin.getId()).getIsActive()).isNotEqualTo(false);
    }

    @Test
    void staysOutOfTheAdminOnlyParts() throws Exception {
        assertThat(status(get("/api/admin/audit"))).isEqualTo(403);
        assertThat(status(get("/api/admin/email/outbox"))).isEqualTo(403);
        assertThat(status(get("/api/admin/exams"))).isEqualTo(403);
        assertThat(status(get("/api/admin/messages/reports"))).isEqualTo(403);
        assertThat(status(get("/api/admin/teachers/" + teacher.getId() + "/feedback"))).isEqualTo(403);
        assertThat(send(post("/api/admin/course-sections/" + section.getId() + "/reopen-grades"),
                "{\"reason\": \"x\"}")).isEqualTo(403);
        assertThat(send(post("/api/admin/users/" + student.getUser().getId() + "/role"),
                "{\"role\": \"ADMIN\"}")).isEqualTo(403);
        assertThat(send(post("/api/admin/semesters"), "{}")).isEqualTo(403);
        assertThat(status(get("/api/teacher/sections"))).isEqualTo(403);
        assertThat(status(get("/api/student/enrollments"))).isEqualTo(403);
    }
}
