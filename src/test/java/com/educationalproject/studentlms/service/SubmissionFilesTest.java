package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.SubmissionFile;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.security.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Files handed in with work, over HTTP through the real security rules, against the configured MySQL database.
 * Everything runs in one test transaction that is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SubmissionFilesTest {

    static final byte[] PDF = {'%', 'P', 'D', 'F', 0, 1, (byte) 0xFF};

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtService jwt;

    DbFixture f;
    Student ali;
    Student other;
    Teacher teacher;
    Teacher otherTeacher;
    User admin;
    CourseSection section;
    Assessment homework;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        ali = f.student("Ali");
        other = f.student("Other");
        teacher = f.teacher("Teacher");
        otherTeacher = f.teacher("Stranger");
        admin = f.user("Admin", User.Role.ADMIN);
        section = f.section(f.course("101"), "A");
        f.enroll(ali, section, "ACTIVE");
        f.enroll(other, section, "ACTIVE");
        f.persist(new TeacherCourseSection(), t -> { t.setTeacher(teacher); t.setCourseSection(section); });
        homework = f.assessment(section, "Homework", "10");
        f.flushAndClear();
    }

    private String token(User user) {
        return "Bearer " + jwt.generateToken(user.getEmail(), user.getRole().name(), null);
    }

    private static MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("files", name, "text/html", content);
    }

    private ResultActions submit(MockMultipartFile... files) throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/student/submit");
        for (MockMultipartFile x : files) {
            request.file(x);
        }
        return mvc.perform(request.param("assessmentId", homework.getId().toString())
                .header("Authorization", token(ali.getUser())));
    }

    private List<SubmissionFile> saved() {
        f.flushAndClear();
        return em.createQuery("select x from SubmissionFile x where x.submission.assessment.id = :id order by x.id",
                SubmissionFile.class).setParameter("id", homework.getId()).getResultList();
    }

    private ResultActions open(Integer id, User user) throws Exception {
        return mvc.perform(get("/api/submission-files/" + id).header("Authorization", token(user)));
    }

    @Test
    void theStudentAndTheSectionsTeachersCanOpenThem() throws Exception {
        submit(file("C:\\work\\Tapşırıq 1.PDF", PDF), file("notes.txt", "hi".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isOk());

        List<SubmissionFile> files = saved();
        assertThat(files).extracting(SubmissionFile::getFileName).containsExactly("Tapşırıq 1.PDF", "notes.txt");
        Integer id = files.get(0).getId();

        for (User reader : List.of(ali.getUser(), teacher.getUser())) {
            open(id, reader).andExpect(status().isOk())
                    .andExpect(content().bytes(PDF))
                    // Saved, never shown by the browser, whatever type the sender claimed.
                    .andExpect(header().string("Content-Disposition", startsWith("attachment")))
                    .andExpect(header().string("Content-Type", "application/octet-stream"))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        }
        for (User stranger : List.of(other.getUser(), otherTeacher.getUser(), admin)) {
            open(id, stranger).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/submission-files/" + id)).andExpect(status().isUnauthorized());
        open(0, ali.getUser()).andExpect(status().isBadRequest());

        mvc.perform(get("/api/student/assessments/" + section.getId()).header("Authorization", token(ali.getUser())))
                .andExpect(jsonPath("$[0].submission.files[0].id").value(id))
                .andExpect(jsonPath("$[0].submission.files[0].size").value(PDF.length))
                .andExpect(jsonPath("$[0].submission.files[1].name").value("notes.txt"));
        mvc.perform(get("/api/teacher/assessments/" + homework.getId() + "/submissions")
                        .header("Authorization", token(teacher.getUser())))
                .andExpect(jsonPath("$.rows[?(@.studentId == " + ali.getId() + ")].files[0].name").value("Tapşırıq 1.PDF"))
                .andExpect(jsonPath("$.rows[?(@.studentId == " + other.getId() + ")].files[0]").isEmpty());
    }

    @Test
    void refusedFilesSaveNothing() throws Exception {
        MockMultipartFile good = file("a.pdf", PDF);
        submit(good, file("virus.exe", PDF)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("virus.exe")));
        submit(good, file("page.html", PDF)).andExpect(status().isBadRequest());
        submit(good, file("noextension", PDF)).andExpect(status().isBadRequest());
        submit(good, file("empty.pdf", new byte[0])).andExpect(status().isBadRequest());
        submit(good, file("big.pdf", new byte[SubmissionFileService.MAX_BYTES + 1])).andExpect(status().isBadRequest());
        submit(good, good, good, good, good, good).andExpect(status().isBadRequest());
        submit().andExpect(status().isBadRequest());
        assertThat(saved()).isEmpty();

        submit(good).andExpect(status().isOk());
        submit(good).andExpect(status().isConflict());
        assertThat(saved()).hasSize(1);
    }

    @Test
    void aFileOfTheLargestSizeIsKeptWhole() throws Exception {
        byte[] big = new byte[SubmissionFileService.MAX_BYTES];
        big[big.length - 1] = 7;
        submit(file("big.zip", big)).andExpect(status().isOk());
        byte[] back = open(saved().get(0).getId(), teacher.getUser()).andReturn().getResponse().getContentAsByteArray();
        assertThat(java.util.Arrays.equals(back, big)).isTrue();
    }

    @Test
    void csvImportsKeepTheirOwnLimit() throws Exception {
        mvc.perform(multipart("/api/admin/import/students/check")
                        .file(new MockMultipartFile("file", "s.csv", "text/csv", new byte[5 * 1024 * 1024 + 1]))
                        .header("Authorization", token(admin)))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.error").value(startsWith("The file is larger than 5 MB")));
    }
}
