package com.educationalproject.studentlms.security;

import com.educationalproject.studentlms.config.GlobalExceptionHandler;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import com.educationalproject.studentlms.config.SecurityConfig;
import com.educationalproject.studentlms.controller.AuthController;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer tests for SecurityConfig, the JWT filter and login. No database: UserRepository is mocked.
 * A small probe controller exposes one endpoint under each protected URL group.
 */
@WebMvcTest(
        controllers = {AuthController.class, SecurityRulesTest.ProbeController.class},
        properties = {
                "app.jwt.secret=test-secret-key-that-is-long-enough-for-hs256-signing",
                "app.jwt.expiration-ms=3600000"
        })
@Import({SecurityConfig.class, JwtService.class, CustomUserDetailsService.class, SecurityRulesTest.ProbeController.class,
        GlobalExceptionHandler.class, AuthService.class, LoginAttemptLimiter.class, OneTimeCodes.class,
        com.educationalproject.studentlms.config.ClockConfig.class,
        com.educationalproject.studentlms.security.sso.SsoSettings.class, com.educationalproject.studentlms.security.sso.SsoService.class,
        com.educationalproject.studentlms.security.sso.ExchangeCodes.class})
class SecurityRulesTest {

    static final String SECRET = "test-secret-key-that-is-long-enough-for-hs256-signing";

    @RestController
    static class ProbeController {
        @GetMapping("/api/admin/probe") String admin() { return "ok"; }
        @GetMapping("/api/teacher/probe") String teacher() { return "ok"; }
        @GetMapping("/api/student/probe") String student() { return "ok"; }
        @GetMapping("/api/student/probe/{sectionId}") String studentById(@PathVariable Integer sectionId) { return "ok"; }
        @GetMapping("/api/student/probe-query") String studentQuery(@RequestParam Integer semesterId) { return "ok"; }
        @GetMapping("/api/messages/probe") String messages() { return "ok"; }
        @PostMapping("/api/account/password") String changePassword() { return "ok"; }
        @GetMapping("/api/account/me") String me() { return "ok"; }
        @GetMapping("/api/students/probe") String studentsOther() { return "ok"; }
        @PostMapping("/api/students/register") String registerStudent() { return "ok"; }
        @PostMapping("/api/teachers/register") String registerTeacher() { return "ok"; }
    }

    @Autowired MockMvc mvc;
    @Autowired JwtService jwtService;
    @Autowired PasswordEncoder passwordEncoder;

    @MockitoBean UserRepository userRepository;
    @MockitoBean com.educationalproject.studentlms.service.AuditService audit;
    @Autowired OneTimeCodes codes;

    @BeforeEach
    void users() {
        givenUser("admin@uni.edu", User.Role.ADMIN, true);
        givenUser("teacher@uni.edu", User.Role.TEACHER, true);
        givenUser("student@uni.edu", User.Role.STUDENT, true);
        givenUser("inactive@uni.edu", User.Role.STUDENT, false);
    }

    // ---------- who may call what ----------

    @ParameterizedTest(name = "{0} on {1} -> {2}")
    @CsvSource({
            "ADMIN,   /api/admin/probe,    200",
            "TEACHER, /api/admin/probe,    403",
            "STUDENT, /api/admin/probe,    403",
            "ADMIN,   /api/teacher/probe,  403",
            "TEACHER, /api/teacher/probe,  200",
            "STUDENT, /api/teacher/probe,  403",
            "ADMIN,   /api/student/probe,  403",
            "TEACHER, /api/student/probe,  403",
            "STUDENT, /api/student/probe,  200",
            "ADMIN,   /api/messages/probe, 200",
            "TEACHER, /api/messages/probe, 200",
            "STUDENT, /api/messages/probe, 200",
            "STUDENT, /api/students/probe, 200",
    })
    void roleRules(String role, String path, int expectedStatus) throws Exception {
        mvc.perform(withToken(get(path), tokenFor(role)))
                .andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest(name = "{0} registers a teacher -> {1}")
    @CsvSource({"ADMIN, 200", "TEACHER, 403", "STUDENT, 403"})
    void onlyAdminRegistersTeachers(String role, int expectedStatus) throws Exception {
        mvc.perform(withToken(post("/api/teachers/register"), tokenFor(role)))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    void forbiddenHasJsonBody() throws Exception {
        mvc.perform(withToken(get("/api/admin/probe"), tokenFor("STUDENT")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error").value("Access denied"));
    }

    // ---------- registration is admin-only ----------

    @ParameterizedTest(name = "{0} registers a student -> {1}")
    @CsvSource({"ADMIN, 200", "TEACHER, 403", "STUDENT, 403"})
    void onlyAdminRegistersStudents(String role, int expectedStatus) throws Exception {
        mvc.perform(withToken(post("/api/students/register"), tokenFor(role)))
                .andExpect(status().is(expectedStatus));
    }

    @ParameterizedTest(name = "{0} without login -> 401")
    @CsvSource({"/api/students/register", "/api/teachers/register"})
    void registrationNeedsLogin(String path) throws Exception {
        mvc.perform(post(path)).andExpect(status().isUnauthorized());
    }

    // ---------- missing or bad tokens -> 401, never 500 ----------

    @ParameterizedTest(name = "{0}")
    @CsvSource({"/api/admin/probe", "/api/teacher/probe", "/api/student/probe", "/api/messages/probe", "/api/students/probe"})
    void noTokenIsUnauthorized(String path) throws Exception {
        mvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Authentication required"));
    }

    @Test
    void garbageTokenIsUnauthorized() throws Exception {
        mvc.perform(withToken(get("/api/messages/probe"), "not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenSignedWithAnotherKeyIsUnauthorized() throws Exception {
        String forged = new JwtService("a-completely-different-secret-key-for-forging-tokens", 3600000)
                .generateToken("admin@uni.edu", "ADMIN");

        mvc.perform(withToken(get("/api/admin/probe"), forged))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenIsUnauthorized() throws Exception {
        String expired = new JwtService(SECRET, -60_000).generateToken("admin@uni.edu", "ADMIN");

        mvc.perform(withToken(get("/api/admin/probe"), expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenForDeletedUserIsUnauthorized() throws Exception {
        String token = jwtService.generateToken("gone@uni.edu", "ADMIN");
        when(userRepository.findByEmail("gone@uni.edu")).thenReturn(Optional.empty());

        mvc.perform(withToken(get("/api/admin/probe"), token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenOfDeactivatedUserIsUnauthorized() throws Exception {
        String token = jwtService.generateToken("inactive@uni.edu", "STUDENT");

        mvc.perform(withToken(get("/api/student/probe"), token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void roleComesFromDatabaseNotFromToken() throws Exception {
        // A student's token claiming ADMIN must not open admin endpoints
        String token = jwtService.generateToken("student@uni.edu", "ADMIN");

        mvc.perform(withToken(get("/api/admin/probe"), token))
                .andExpect(status().isForbidden());
    }

    @Test
    void badTokenOnPublicEndpointDoesNotBlockIt() throws Exception {
        // login stays public: a stale token must not stop a user from logging in again
        mvc.perform(withToken(post("/api/auth/login"), "not.a.jwt")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid email or password"));
    }

    // ---------- login ----------

    @Nested
    class Login {

        @Test
        void correctPasswordReturnsTokenThatWorks() throws Exception {
            String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"teacher@uni.edu\",\"password\":\"Password-123\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value("TEACHER"))
                    .andExpect(jsonPath("$.email").value("teacher@uni.edu"))
                    .andReturn().getResponse().getContentAsString();
            String token = body.replaceAll(".*\"token\"\\s*:\\s*\"([^\"]+)\".*", "$1");

            mvc.perform(withToken(get("/api/teacher/probe"), token)).andExpect(status().isOk());
        }

        @Test
        void wrongPasswordIsRejected() throws Exception {
            login("teacher@uni.edu", "wrong-password")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("Invalid email or password"));
        }

        @Test
        void unknownEmailGetsSameMessageAsWrongPassword() throws Exception {
            when(userRepository.findByEmail("nobody@uni.edu")).thenReturn(Optional.empty());

            login("nobody@uni.edu", "Password-123")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("Invalid email or password"));
        }

        @Test
        void missingPasswordIsRejectedCleanly() throws Exception {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"teacher@uni.edu\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("Invalid email or password"));
        }

        @Test
        void deactivatedUserCannotLogIn() throws Exception {
            login("inactive@uni.edu", "Password-123")
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error").value("This account is deactivated"));
        }

        @Test
        void afterFiveFailuresTheEmailIsBlockedEvenForTheRightPassword() throws Exception {
            User u = givenUser("guesser@uni.edu", User.Role.STUDENT, true);
            for (int i = 0; i < 5; i++) {
                login("guesser@uni.edu", "wrong-" + i).andExpect(status().isBadRequest());
            }

            login("guesser@uni.edu", "Password-123")
                    .andExpect(status().isTooManyRequests())
                    .andExpect(header().exists("Retry-After"))
                    .andExpect(jsonPath("$.error").value("Too many failed logins. Try again in 15 minutes."));
            assertThat(u.getEmail()).isEqualTo("guesser@uni.edu");
        }

        @Test
        void unknownEmailsCountTowardTheLimitToo() throws Exception {
            when(userRepository.findByEmail("ghost@uni.edu")).thenReturn(Optional.empty());
            for (int i = 0; i < 5; i++) {
                login("ghost@uni.edu", "Password-123").andExpect(status().isBadRequest());
            }
            login("ghost@uni.edu", "Password-123").andExpect(status().isTooManyRequests());
        }

        @Test
        void aOneTimeCodeLogsInOnceAndRequiresANewPassword() throws Exception {
            User u = givenUser("coded@uni.edu", User.Role.STUDENT, true);
            u.setResetCodeHash(codes.hash("ABCD-EFGH-JKMN"));
            u.setResetCodeExpiresAt(java.time.LocalDateTime.now().plusHours(1));

            login("coded@uni.edu", "abcd efgh jkmn")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.mustChangePassword").value(true));
            assertThat(u.isMustChangePassword()).isTrue();
            assertThat(u.getResetCodeHash()).isNull();

            login("coded@uni.edu", "ABCD-EFGH-JKMN").andExpect(status().isBadRequest());
        }

        @Test
        void anExpiredCodeDoesNotWork() throws Exception {
            User u = givenUser("late@uni.edu", User.Role.STUDENT, true);
            u.setResetCodeHash(codes.hash("ABCD-EFGH-JKMN"));
            u.setResetCodeExpiresAt(java.time.LocalDateTime.now().minusMinutes(1));

            login("late@uni.edu", "ABCD-EFGH-JKMN").andExpect(status().isBadRequest());
        }

        private org.springframework.test.web.servlet.ResultActions login(String email, String password) throws Exception {
            return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
        }
    }

    // ---------- helpers ----------

    // ---------- own account ----------

    @ParameterizedTest(name = "{0} can change own password")
    @CsvSource({"ADMIN", "TEACHER", "STUDENT"})
    void everyRoleCanReachChangePassword(String role) throws Exception {
        mvc.perform(withToken(post("/api/account/password"), tokenFor(role))).andExpect(status().isOk());
    }

    // ---------- password changes end old sessions; a forced change comes first ----------

    @Test
    void aTokenIssuedBeforeThePasswordChangedIsRefused() throws Exception {
        User u = givenUser("changed@uni.edu", User.Role.STUDENT, true);
        String token = jwtService.generateToken("changed@uni.edu", "STUDENT");
        u.setPasswordChangedAt(java.time.LocalDateTime.now().plusMinutes(1));

        mvc.perform(withToken(get("/api/student/probe"), token)).andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenIssuedAfterThePasswordChangedWorks() throws Exception {
        User u = givenUser("changed@uni.edu", User.Role.STUDENT, true);
        u.setPasswordChangedAt(java.time.LocalDateTime.now().minusMinutes(1).withNano(0));
        String token = jwtService.generateToken("changed@uni.edu", "STUDENT", u.getPasswordChangedAt());

        mvc.perform(withToken(get("/api/student/probe"), token)).andExpect(status().isOk());
    }

    @Test
    void aTokenFromBeforeTheLatestChangeIsRefusedEvenWithinTheSameSecond() throws Exception {
        User u = givenUser("changed@uni.edu", User.Role.STUDENT, true);
        java.time.LocalDateTime first = java.time.LocalDateTime.now().withNano(0);
        String old = jwtService.generateToken("changed@uni.edu", "STUDENT", first);
        // The next change (e.g. an admin issuing a code) is stored one second later at the least.
        u.setPasswordChangedAt(first.plusSeconds(1));
        String current = jwtService.generateToken("changed@uni.edu", "STUDENT", u.getPasswordChangedAt());

        mvc.perform(withToken(get("/api/student/probe"), old)).andExpect(status().isUnauthorized());
        mvc.perform(withToken(get("/api/student/probe"), current)).andExpect(status().isOk());
    }

    @Test
    void untilThePasswordIsChangedOnlyMeAndChangingItWork() throws Exception {
        User u = givenUser("forced@uni.edu", User.Role.ADMIN, true);
        u.setMustChangePassword(true);
        String token = jwtService.generateToken("forced@uni.edu", "ADMIN");

        mvc.perform(withToken(get("/api/admin/probe"), token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Change your password first"));
        mvc.perform(withToken(get("/api/messages/probe"), token)).andExpect(status().isForbidden());
        mvc.perform(withToken(get("/api/account/me"), token)).andExpect(status().isOk());
        mvc.perform(withToken(post("/api/account/password"), token)).andExpect(status().isOk());
    }

    @Test
    void changePasswordNeedsLogin() throws Exception {
        mvc.perform(post("/api/account/password")).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest(name = "{0} on admin user actions -> 403")
    @CsvSource({"TEACHER", "STUDENT"})
    void onlyAdminManagesAccounts(String role) throws Exception {
        mvc.perform(withToken(get("/api/admin/probe"), tokenFor(role))).andExpect(status().isForbidden());
    }

    // ---------- wrong value types ----------

    @Test
    void nonNumericPathIdIsClearBadRequest() throws Exception {
        mvc.perform(withToken(get("/api/student/probe/abc"), tokenFor("STUDENT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("sectionId must be a whole number"));
    }

    @Test
    void nonNumericQueryValueIsClearBadRequest() throws Exception {
        mvc.perform(withToken(get("/api/student/probe-query").param("semesterId", "1.5"), tokenFor("STUDENT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("semesterId must be a whole number"));
    }

    private String tokenFor(String role) {
        return jwtService.generateToken(role.toLowerCase() + "@uni.edu", role);
    }

    private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }

    private User givenUser(String email, User.Role role, boolean active) {
        User u = new User();
        u.setEmail(email);
        u.setRole(role);
        u.setIsActive(active);
        u.setFirstName("Test");
        u.setLastName("User");
        u.setPasswordHash(passwordEncoder.encode("Password-123"));
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(u));
        return u;
    }
}
