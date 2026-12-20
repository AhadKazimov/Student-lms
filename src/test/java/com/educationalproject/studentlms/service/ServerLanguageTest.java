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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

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
    void requestsTheAppCannotReadGetTheUsualShape() throws Exception {
        String auth = "Bearer " + registrarToken;

        MockHttpServletResponse notJson = send(post("/api/messages/conversations").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"recipientId\":"));
        assertThat(notJson.getStatus()).isEqualTo(400);
        assertThat(body(notJson)).isEqualTo("{\"error\":\"The request body is not valid JSON\"}");

        MockHttpServletResponse wrongType = send(post("/api/messages/conversations").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"recipientId\":\"abc\"}"));
        assertThat(wrongType.getStatus()).isEqualTo(400);
        assertThat(body(wrongType)).isEqualTo("{\"error\":\"recipientId has a value of the wrong type\"}");

        MockHttpServletResponse notJsonType = send(post("/api/messages/conversations").header("Authorization", auth)
                .contentType(MediaType.TEXT_PLAIN).content("hello"));
        assertThat(notJsonType.getStatus()).isEqualTo(415);
        assertThat(body(notJsonType)).contains("Send the request body as JSON");

        MockHttpServletResponse wrongMethod = send(delete("/api/account/me").header("Authorization", auth));
        assertThat(wrongMethod.getStatus()).isEqualTo(405);
        assertThat(body(wrongMethod)).isEqualTo("{\"error\":\"DELETE is not allowed here\"}");
        assertThat(wrongMethod.getHeader("Allow")).contains("GET");

        MockHttpServletResponse unknown = send(get("/api/no-such-thing").header("Authorization", auth));
        assertThat(unknown.getStatus()).isEqualTo(404);
        assertThat(body(unknown)).isEqualTo("{\"error\":\"Not found: /api/no-such-thing\"}");

        MockHttpServletResponse inRussian = send(post("/api/messages/conversations").header("Authorization", auth)
                .header("Accept-Language", "ru").contentType(MediaType.APPLICATION_JSON).content("{\"recipientId\":\"abc\"}"));
        assertThat(body(inRussian)).contains("У поля recipientId значение неверного типа");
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
