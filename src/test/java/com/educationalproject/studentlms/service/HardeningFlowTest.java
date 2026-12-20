package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The hardening rules end to end, over HTTP: through the real security filters, controllers, services and MySQL.
 * Everything runs in one test transaction that is rolled back, so nothing is left in the database.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HardeningFlowTest {

    static final String ADMIN_PASSWORD = "admin-flow-secret";
    static final String TEACHER_PASSWORD = "teacher-flow-secret";

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired PasswordEncoder passwordEncoder;

    DbFixture f;
    User admin;
    Teacher nigar;
    CourseSection a;
    Submission aliHw;
    /** Every request comes from its own made-up address, so the per-address login limit of other tests is not hit. */
    String ip;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        ip = "10.77." + (f.tag.hashCode() & 0xff) + ".1";
        admin = f.user("Admin", User.Role.ADMIN);
        admin.setPasswordHash(passwordEncoder.encode(ADMIN_PASSWORD));
        nigar = f.teacher("Huseynova");
        nigar.getUser().setPasswordHash(passwordEncoder.encode(TEACHER_PASSWORD));
        a = f.section(f.course("CS"), "A");
        f.assign(nigar, a);
        Student ali = f.student("Aliyev");
        f.enroll(ali, a, "ACTIVE");
        Assessment hw = f.assessment(a, "HW1", "100");
        aliHw = f.persist(new Submission(), s -> {
            s.setStudent(ali);
            s.setAssessment(hw);
            s.setTextAnswer("answer");
            s.setSubmittedAt(LocalDateTime.of(2026, 9, 19, 10, 0));
            s.setStatus("SUBMITTED");
        });
        f.flushAndClear();
    }

    @Test
    void newAccountCodeForcedChangeAndOldSessionsEnding() throws Exception {
        String adminToken = loginOk(admin.getEmail(), ADMIN_PASSWORD, false);

        // A new student gets a one-time code, not a password.
        String created = send(post("/api/students/register"), adminToken, Map.of(
                "firstName", "New", "lastName", "Student", "email", f.email("newstudent"),
                "universityNumber", "U-" + f.tag, "specializationId", f.spec.getId(), "admissionYear", 2026))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(created, "$.oneTimeCode");
        assertThat(created).doesNotContain("passwordHash");

        // The code works typed loosely (lower case, no dashes), and only once.
        String first = loginOk(f.email("newstudent"), code.toLowerCase().replace("-", ""), true);
        login(f.email("newstudent"), code).andExpect(status().isBadRequest());

        // Until a new password is chosen, only "who am I" and changing the password work.
        call(get("/api/student/enrollments"), first)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Change your password first"));
        call(get("/api/account/me"), first).andExpect(status().isOk()).andExpect(jsonPath("$.mustChangePassword").value(true));

        // A weak password is refused; a good one gives a new token and ends the old one.
        send(post("/api/account/password"), first, body(null, "password123")).andExpect(status().isBadRequest());
        String changed = send(post("/api/account/password"), first, body(null, "my-own-secret-9"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String second = JsonPath.read(changed, "$.token");
        call(get("/api/account/me"), first).andExpect(status().isUnauthorized());
        call(get("/api/student/enrollments"), second).andExpect(status().isOk());
        loginOk(f.email("newstudent"), "my-own-secret-9", false);
    }

    @Test
    void stayingLoggedInGivesANewTokenOnlyForACurrentActiveSession() throws Exception {
        String first = loginOk(nigar.getUser().getEmail(), TEACHER_PASSWORD, false);

        String renewed = JsonPath.read(call(post("/api/account/session"), first)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.token");
        call(get("/api/teacher/sections"), renewed).andExpect(status().isOk());
        // The old token still works until it runs out: this is the same session, not a new password.
        call(get("/api/account/me"), first).andExpect(status().isOk());
        call(post("/api/account/session"), null).andExpect(status().isUnauthorized());

        // A deactivated account cannot renew.
        em.find(User.class, nigar.getUser().getId()).setIsActive(false);
        em.flush();
        call(post("/api/account/session"), renewed).andExpect(status().isUnauthorized());
    }

    @Test
    void submittingLocksGradesAndReopeningIsLoggedWithTheReason() throws Exception {
        String adminToken = loginOk(admin.getEmail(), ADMIN_PASSWORD, false);
        String teacher = loginOk(nigar.getUser().getEmail(), TEACHER_PASSWORD, false);

        send(post("/api/teacher/grade"), teacher, Map.of("submissionId", aliHw.getId(), "score", 9, "version", aliHwVersion()))
                .andExpect(status().isOk());
        call(post("/api/teacher/sections/" + a.getId() + "/submit-grades"), teacher).andExpect(status().isOk());

        // Locked: the teacher can no longer change a grade.
        send(post("/api/teacher/grade"), teacher, Map.of("submissionId", aliHw.getId(), "score", 10, "version", aliHwVersion()))
                .andExpect(status().isConflict());

        send(post("/api/admin/course-sections/" + a.getId() + "/reopen-grades"), adminToken, Map.of("reason", "Wrong score for Ali"))
                .andExpect(status().isOk());
        send(post("/api/teacher/grade"), teacher, Map.of("submissionId", aliHw.getId(), "score", 10, "version", aliHwVersion()))
                .andExpect(status().isOk());

        String log = call(get("/api/admin/audit?sectionId=" + a.getId()), adminToken)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> actions = JsonPath.read(log, "$.items[*].action");
        // Newest first.
        assertThat(actions).containsExactly("GRADE_CHANGED", "GRADES_REOPENED", "GRADES_SUBMITTED", "FINAL_GRADE_SET", "GRADE_GIVEN");
        List<String> reasons = JsonPath.read(log, "$.items[?(@.action == 'GRADES_REOPENED')].reason");
        assertThat(reasons).containsExactly("Wrong score for Ali");

        // Only admins read the log.
        call(get("/api/admin/audit"), teacher).andExpect(status().isForbidden());
    }

    @Test
    void anAdminCodeEndsTheUsersSessionsAndTheirOldPassword() throws Exception {
        String adminToken = loginOk(admin.getEmail(), ADMIN_PASSWORD, false);
        String teacher = loginOk(nigar.getUser().getEmail(), TEACHER_PASSWORD, false);

        String issued = call(post("/api/admin/users/" + nigar.getUser().getId() + "/reset-code"), adminToken)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        call(get("/api/teacher/sections"), teacher).andExpect(status().isUnauthorized());
        login(nigar.getUser().getEmail(), TEACHER_PASSWORD).andExpect(status().isBadRequest());
        loginOk(nigar.getUser().getEmail(), JsonPath.read(issued, "$.code"), true);
    }

    @Test
    void repeatedFailuresBlockTheEmailEvenWithTheRightPassword() throws Exception {
        String email = nigar.getUser().getEmail();
        for (int i = 0; i < 5; i++) {
            login(email, "wrong-" + i).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("Invalid email or password"));
        }
        login(email, TEACHER_PASSWORD)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        // An unknown email gets the same answer as a wrong password.
        login(f.email("nobody"), "whatever-1").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid email or password"));
    }

    // ---------- helpers ----------

    private ResultActions login(String email, String password) throws Exception {
        return send(post("/api/auth/login"), null, body2(email, password));
    }

    private String loginOk(String email, String password, boolean mustChange) throws Exception {
        String reply = login(email, password)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(mustChange))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reply, "$.token");
    }

    private ResultActions call(MockHttpServletRequestBuilder req, String token) throws Exception {
        return mvc.perform(withAuth(req, token));
    }

    private ResultActions send(MockHttpServletRequestBuilder req, String token, Map<String, ?> body) throws Exception {
        return mvc.perform(withAuth(req, token).contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private MockHttpServletRequestBuilder withAuth(MockHttpServletRequestBuilder req, String token) {
        req.with(r -> { r.setRemoteAddr(ip); return r; });
        return token == null ? req : req.header("Authorization", "Bearer " + token);
    }

    private static Map<String, Object> body(String current, String next) {
        var m = new java.util.HashMap<String, Object>();
        m.put("currentPassword", current);
        m.put("newPassword", next);
        return m;
    }

    private static Map<String, Object> body2(String email, String password) {
        return Map.of("email", email, "password", password);
    }

    private static String json(Map<String, ?> m) {
        StringBuilder sb = new StringBuilder("{");
        m.forEach((k, v) -> {
            if (sb.length() > 1) sb.append(',');
            sb.append('"').append(k).append("\":");
            sb.append(v == null ? "null" : v instanceof Number ? v.toString() : "\"" + v.toString().replace("\"", "\\\"") + "\"");
        });
        return sb.append('}').toString();
    }

    @Test
    void aSaveFromAnOlderVersionIsAConflictTheScreenCanRecognise() throws Exception {
        String teacher = loginOk(nigar.getUser().getEmail(), TEACHER_PASSWORD, false);
        Integer opened = aliHwVersion();
        send(post("/api/teacher/grade"), teacher, Map.of("submissionId", aliHw.getId(), "score", 7, "version", opened))
                .andExpect(status().isOk());
        em.flush(); // the test is one transaction; a real request would have committed here
        send(post("/api/teacher/grade"), teacher, Map.of("submissionId", aliHw.getId(), "score", 2, "version", opened))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"))
                .andExpect(jsonPath("$.error").value("Someone else changed this since you opened it. Reload to see their change."));
        // Without a version the edit is refused outright.
        send(post("/api/teacher/grade"), teacher, Map.of("submissionId", aliHw.getId(), "score", 2))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theImportEndpointsGiveATemplateCheckAFileAndAreForAdminsOnly() throws Exception {
        String adminToken = loginOk(admin.getEmail(), ADMIN_PASSWORD, false);
        String teacher = loginOk(nigar.getUser().getEmail(), TEACHER_PASSWORD, false);

        call(get("/api/admin/import/courses/template"), adminToken)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"courses-template.csv\""))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .startsWith("courseCode,courseName,department,credits,description\r\n"));

        var file = new org.springframework.mock.web.MockMultipartFile("file", "c.csv", "text/csv",
                "code,name\nX,Y\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        upload("/api/admin/import/courses/check", file, adminToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canImport").value(false))
                .andExpect(jsonPath("$.fileName").value("c.csv"))
                .andExpect(jsonPath("$.fileProblems[0]").value(org.hamcrest.Matchers.containsString("Unknown column \"code\"")));
        upload("/api/admin/import/courses", file, adminToken)
                .andExpect(status().isBadRequest());
        upload("/api/admin/import/rooms/check", file, adminToken)
                .andExpect(status().isBadRequest());
        upload("/api/admin/import/courses/check", file, teacher)
                .andExpect(status().isForbidden());
    }

    @Test
    void emailSettingsAreYourOwnAndTheOutboxIsForAdminsOnly() throws Exception {
        String adminToken = loginOk(admin.getEmail(), ADMIN_PASSWORD, false);
        String teacher = loginOk(nigar.getUser().getEmail(), TEACHER_PASSWORD, false);

        call(get("/api/account/email-settings"), teacher)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailEnabled").value(false))
                .andExpect(jsonPath("$.kinds[?(@.kind == 'EXAM_REVIEWED')].on").value(true))
                .andExpect(jsonPath("$.kinds[?(@.kind == 'GRADES_AVAILABLE')]").isEmpty());
        mvc.perform(withAuth(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/account/email-settings"),
                teacher).contentType(MediaType.APPLICATION_JSON).content("{\"off\":[\"EXAM_REVIEWED\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kinds[?(@.kind == 'EXAM_REVIEWED')].on").value(false));
        mvc.perform(withAuth(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/account/email-settings"),
                teacher).contentType(MediaType.APPLICATION_JSON).content("{\"off\":[\"ACCOUNT_CODE\"]}"))
                .andExpect(status().isBadRequest());

        call(get("/api/admin/email/outbox?status=FAILED"), adminToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
        call(get("/api/admin/email/counts"), adminToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.emailEnabled").value(false));
        call(get("/api/admin/email/outbox"), teacher).andExpect(status().isForbidden());
    }

    private ResultActions upload(String path, org.springframework.mock.web.MockMultipartFile file, String token) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(path).file(file)
                .header("Authorization", "Bearer " + token));
    }

    private Integer aliHwVersion() {
        return DbFixture.versionOf(em, com.educationalproject.studentlms.entity.Submission.class, aliHw.getId());
    }
}
