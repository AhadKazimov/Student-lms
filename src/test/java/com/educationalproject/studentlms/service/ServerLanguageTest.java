package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.security.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Error messages come back in the language of Accept-Language, over HTTP through the real handlers, against the
 * configured MySQL database. Everything runs in one test transaction that is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ServerLanguageTest {

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtService jwt;

    String registrarToken;

    @BeforeEach
    void fixtures() {
        DbFixture f = new DbFixture(em);
        User registrar = f.user("Registrar", User.Role.REGISTRAR);
        f.flushAndClear();
        registrarToken = jwt.generateToken(registrar.getEmail(), "REGISTRAR", null);
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse();
    }

    private static String body(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void messagesFromTheServicesAreTranslated() throws Exception {
        var request = get("/api/admin/course-sections/987654321").header("Authorization", "Bearer " + registrarToken);
        assertThat(body(send(request.header("Accept-Language", "az")))).contains("Kurs qrupu tapılmadı: 987654321");
    }

    @Test
    void englishStaysEnglish() throws Exception {
        var request = get("/api/admin/course-sections/987654321").header("Authorization", "Bearer " + registrarToken);
        assertThat(body(send(request))).contains("Course section not found: 987654321");
    }

    @Test
    void eachPersonKeepsTheLanguageOfTheirEmails() throws Exception {
        String auth = "Bearer " + registrarToken;
        assertThat(body(send(get("/api/account/me").header("Authorization", auth)))).contains("\"language\":\"en\"");

        MockHttpServletResponse saved = send(put("/api/account/language").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"RU\"}"));
        assertThat(saved.getStatus()).isEqualTo(200);
        assertThat(body(send(get("/api/account/me").header("Authorization", auth)))).contains("\"language\":\"ru\"");

        MockHttpServletResponse refused = send(put("/api/account/language").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"de\"}"));
        assertThat(refused.getStatus()).isEqualTo(400);
        assertThat(body(refused)).contains("language must be one of en, az, ru");
    }

    @Test
    void securityAnswersAreTranslated() throws Exception {
        MockHttpServletResponse noLogin = send(get("/api/admin/users").header("Accept-Language", "ru"));
        assertThat(noLogin.getStatus()).isEqualTo(401);
        assertThat(body(noLogin)).contains("Требуется вход");

        MockHttpServletResponse adminOnly = send(get("/api/admin/audit")
                .header("Authorization", "Bearer " + registrarToken).header("Accept-Language", "ru"));
        assertThat(adminOnly.getStatus()).isEqualTo(403);
        assertThat(body(adminOnly)).contains("Доступ запрещён");
    }
}
