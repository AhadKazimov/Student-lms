package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.Announcement;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.security.JwtService;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Announcements over HTTP through the real security rules, against the configured MySQL database, in a transaction
 * that is rolled back. Their email is in EmailDbTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AnnouncementsTest {

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtService jwt;

    DbFixture f;
    Teacher teacher;
    Teacher colleague;
    Teacher stranger;
    Student ali;
    Student dropped;
    Student outsider;
    CourseSection section;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        teacher = f.teacher("Teacher");
        colleague = f.teacher("Colleague");
        stranger = f.teacher("Stranger");
        ali = f.student("Ali");
        dropped = f.student("Dropped");
        outsider = f.student("Outsider");
        section = f.section(f.course("101"), "A");
        f.assign(teacher, section);
        f.assign(colleague, section);
        f.enroll(ali, section, "ACTIVE");
        f.enroll(dropped, section, "DROPPED");
        f.flushAndClear();
    }

    /** Each request starts with an empty session, as a real one does. */
    private ResultActions as(User user, MockHttpServletRequestBuilder request) throws Exception {
        f.flushAndClear();
        return mvc.perform(request.header("Authorization", "Bearer " + jwt.generateToken(user.getEmail(), user.getRole().name(), null)));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private ResultActions announce(Teacher by, String title, String text) throws Exception {
        return as(by.getUser(), json(post("/api/teacher/announcements"),
                "{\"courseSectionId\":" + section.getId() + ",\"title\":\"" + title + "\",\"text\":\"" + text + "\"}"));
    }

    private static int id(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.announcementId");
    }

    @Test
    void theSectionReadsWhatItsTeacherPosts() throws Exception {
        announce(teacher, "First", "one").andExpect(status().isOk())
                .andExpect(jsonPath("$.editedAt", nullValue())).andExpect(jsonPath("$.createdAt", notNullValue()));
        announce(teacher, " Second ", "two\\nlines").andExpect(status().isOk());

        // Newest first; students who left can still read, like the materials.
        for (Student s : List.of(ali, dropped)) {
            as(s.getUser(), get("/api/student/announcements/" + section.getId())).andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].title", contains("Second", "First")))
                    .andExpect(jsonPath("$[0].text").value("two\nlines"));
        }
        as(colleague.getUser(), get("/api/teacher/sections/" + section.getId() + "/announcements"))
                .andExpect(jsonPath("$", hasSize(2)));

        as(outsider.getUser(), get("/api/student/announcements/" + section.getId())).andExpect(status().isForbidden());
        as(stranger.getUser(), get("/api/teacher/sections/" + section.getId() + "/announcements")).andExpect(status().isForbidden());
        as(ali.getUser(), get("/api/teacher/sections/" + section.getId() + "/announcements")).andExpect(status().isForbidden());
    }

    @Test
    void onlyTheSectionsTeachersWriteThem() throws Exception {
        announce(stranger, "Hello", "x").andExpect(status().isForbidden());
        as(ali.getUser(), json(post("/api/teacher/announcements"), "{}")).andExpect(status().isForbidden());
        announce(teacher, "", "x").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("title is required"));
        announce(teacher, "Hello", " ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("text is required"));
        announce(teacher, "Hello", "x".repeat(5001)).andExpect(status().isBadRequest());

        int id = id(announce(teacher, "Hello", "x"));
        String edit = "{\"title\":\"Hello\",\"text\":\"y\",\"version\":0}";
        as(stranger.getUser(), json(put("/api/teacher/announcements/" + id), edit)).andExpect(status().isForbidden());
        as(stranger.getUser(), delete("/api/teacher/announcements/" + id)).andExpect(status().isForbidden());

        // A colleague may edit it; whoever still has the old version is refused.
        as(colleague.getUser(), json(put("/api/teacher/announcements/" + id), edit)).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1)).andExpect(jsonPath("$.editedAt", notNullValue()))
                .andExpect(jsonPath("$.teacherName").value(teacher.getUser().getFirstName() + " " + teacher.getUser().getLastName()));
        as(teacher.getUser(), json(put("/api/teacher/announcements/" + id), edit)).andExpect(status().isConflict());

        as(teacher.getUser(), delete("/api/teacher/announcements/" + id)).andExpect(status().isNoContent());
        as(ali.getUser(), get("/api/student/announcements/" + section.getId())).andExpect(jsonPath("$", hasSize(0)));
        as(teacher.getUser(), delete("/api/teacher/announcements/" + id)).andExpect(status().isBadRequest());
    }

    @Test
    void theDashboardShowsTheNewestOfCurrentCourses() throws Exception {
        for (int n = 1; n <= 6; n++) {
            announce(teacher, "News " + n, "x");
        }
        f.persist(new Announcement(), a -> {
            a.setCourseSection(em.getReference(CourseSection.class, section.getId()));
            a.setTeacher(em.getReference(Teacher.class, teacher.getId()));
            a.setTitle("Old");
            a.setBody("x");
            a.setCreatedAt(LocalDateTime.now().minusDays(20));
        });
        as(ali.getUser(), get("/api/student/announcements")).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("News 6", "News 5", "News 4", "News 3", "News 2")));
        as(dropped.getUser(), get("/api/student/announcements")).andExpect(jsonPath("$", hasSize(0)));
        as(outsider.getUser(), get("/api/student/announcements")).andExpect(jsonPath("$", hasSize(0)));
    }
}
