package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.security.JwtService;
import com.educationalproject.studentlms.service.assistant.AssistantModel;
import com.educationalproject.studentlms.service.assistant.AssistantUnavailableException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The assistant and the university rules over HTTP, with a stand-in for the model. Rolled back after each test. */
@SpringBootTest(properties = "app.assistant.questions-per-day=2")
@AutoConfigureMockMvc
@Transactional
class AssistantDbTest {

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtService jwt;
    @MockitoBean AssistantModel model;

    DbFixture f;
    Student student;
    User registrar;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        student = f.student("Asker");
        registrar = f.user("Registrar", User.Role.REGISTRAR);
        CourseSection mine = f.section(f.course("101"), "A");
        CourseSection other = f.section(f.course("999"), "A");
        f.enroll(student, mine, "ACTIVE");
        f.enroll(f.student("Someone"), other, "ACTIVE");
        f.assessment(mine, "Essay", "100");
        f.flushAndClear();
        when(model.enabled()).thenReturn(true);
        when(model.answer(any(), any(), any(), any())).thenReturn(new AssistantModel.Reply("You need 60 points.", "attendance", true));
    }

    private ResultActions as(User u, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + jwt.generateToken(u.getEmail(), u.getRole().name(), null)));
    }

    private ResultActions ask(Object body) throws Exception {
        return as(student.getUser(), post("/api/student/assistant").contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.builder().build().writeValueAsString(body)));
    }

    private ResultActions saveRules(User u, String text, Integer version) throws Exception {
        return as(u, put("/api/admin/university-rules").contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.builder().build().writeValueAsString(Map.of("text", text, "version", version))));
    }

    private int rulesVersion() {
        return DbFixture.versionOf(em, com.educationalproject.studentlms.entity.UniversityRules.class, 1);
    }

    @Test
    void answersFromTheRulesAndTheStudentsOwnCourses() throws Exception {
        saveRules(registrar, "A doctor's note excuses an absence. 100% true.", rulesVersion()).andExpect(status().isOk());

        ask(Map.of("question", " How do I pass? ", "earlier", List.of(Map.of("question", "Hi", "answer", "Hello"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("You need 60 points."))
                .andExpect(jsonPath("$.page").value("attendance")).andExpect(jsonPath("$.open").value(true)).andExpect(jsonPath("$.left").value(1));

        ArgumentCaptor<String> rules = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> facts = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> question = ArgumentCaptor.forClass(String.class);
        verify(model).answer(rules.capture(), facts.capture(), any(), question.capture());
        assertThat(question.getValue()).isEqualTo("How do I pass?");
        assertThat(rules.getValue()).contains("A doctor's note excuses an absence. 100% true.").contains("at 25% of the marked classes");
        assertThat(facts.getValue()).contains("T" + f.tag + "101").contains("Essay").doesNotContain("999")
                .doesNotContain(student.getUser().getEmail()).doesNotContain("Asker");
    }

    @Test
    void limitsTheQuestionsOfADayAndDoesNotCountFailures() throws Exception {
        when(model.answer(any(), any(), any(), any())).thenThrow(new AssistantUnavailableException("The assistant is not available right now. Try again later."));
        ask(Map.of("question", "One")).andExpect(status().isServiceUnavailable());
        org.mockito.Mockito.doReturn(new AssistantModel.Reply("Yes", null, false)).when(model).answer(any(), any(), any(), any());
        ask(Map.of("question", "One")).andExpect(status().isOk());
        ask(Map.of("question", "Two")).andExpect(jsonPath("$.left").value(0));
        ask(Map.of("question", "Three")).andExpect(status().isConflict()).andExpect(jsonPath("$.error", containsString("(2)")));
    }

    @Test
    void refusesEmptyAndOverlongQuestions() throws Exception {
        ask(Map.of("question", " ")).andExpect(status().isBadRequest());
        ask(Map.of("question", "x".repeat(1001))).andExpect(status().isBadRequest());
        verify(model, never()).answer(any(), any(), any(), any());
    }

    @Test
    void theRulesCanBeReadWhileTheAssistantIsOff() throws Exception {
        when(model.enabled()).thenReturn(false);
        saveRules(registrar, "Rule one", rulesVersion()).andExpect(status().isOk());
        as(student.getUser(), get("/api/student/assistant")).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false)).andExpect(jsonPath("$.rules").value("Rule one"));
        ask(Map.of("question", "Hi")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void onlyStudentsAskAndOnlyTheOfficeWritesTheRules() throws Exception {
        as(registrar, get("/api/student/assistant")).andExpect(status().isForbidden());
        saveRules(student.getUser(), "No rules!", rulesVersion()).andExpect(status().isForbidden());
        saveRules(f.user("Teach", User.Role.TEACHER), "No rules!", rulesVersion()).andExpect(status().isForbidden());
    }

    @Test
    void anEditFromAnOlderVersionIsRefused() throws Exception {
        int version = rulesVersion();
        saveRules(registrar, "First " + f.tag, version).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(version + 1));
        saveRules(registrar, "Second", version).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_VERSION"));
        saveRules(registrar, "x".repeat(20_001), version + 1).andExpect(status().isBadRequest());
    }
}
