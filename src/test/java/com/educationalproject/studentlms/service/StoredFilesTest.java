package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.StoredFile;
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
 * Files of handed-in work, materials and exam papers, over HTTP through the real security rules, against the configured MySQL database.
 * Everything runs in one test transaction that is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StoredFilesTest {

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

    private List<StoredFile> saved() {
        f.flushAndClear();
        return em.createQuery("select x from StoredFile x where x.submission.assessment.id = :id order by x.id",
                StoredFile.class).setParameter("id", homework.getId()).getResultList();
    }

    private ResultActions open(Integer id, User user) throws Exception {
        return mvc.perform(get("/api/files/" + id).header("Authorization", token(user)));
    }

    @Test
    void theStudentAndTheSectionsTeachersCanOpenThem() throws Exception {
        submit(file("C:\\work\\Tapşırıq 1.PDF", PDF), file("notes.txt", "hi".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isOk());

        List<StoredFile> files = saved();
        assertThat(files).extracting(StoredFile::getFileName).containsExactly("Tapşırıq 1.PDF", "notes.txt");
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
        mvc.perform(get("/api/files/" + id)).andExpect(status().isUnauthorized());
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
        submit(good, file("big.pdf", new byte[StoredFileService.MAX_BYTES + 1])).andExpect(status().isBadRequest());
        submit(good, good, good, good, good, good).andExpect(status().isBadRequest());
        submit().andExpect(status().isBadRequest());
        assertThat(saved()).isEmpty();

        submit(good).andExpect(status().isOk());
        submit(good).andExpect(status().isConflict());
        assertThat(saved()).hasSize(1);
    }

    @Test
    void theStudentCanReplaceTheirWorkUntilItIsDueOrGraded() throws Exception {
        var put = org.springframework.http.HttpMethod.PUT;
        submit(file("wrong.pdf", PDF), file("keep.pdf", PDF)).andExpect(status().isOk());
        Integer wrong = saved().get(0).getId();
        Integer work = saved().get(0).getSubmission().getId();
        String path = "/api/student/submissions/" + work;
        Integer version = DbFixture.versionOf(em, com.educationalproject.studentlms.entity.Submission.class, work);
        var fields = java.util.Map.of("textAnswer", "Now with an answer", "version", version.toString(), "removeFiles", wrong.toString());

        send(put, path, other.getUser(), fields).andExpect(status().isForbidden());
        send(put, path, teacher.getUser(), fields).andExpect(status().isForbidden());
        Integer newer = read(send(put, path, ali.getUser(), fields, file("right.pdf", PDF)).andExpect(status().isOk()), "$.version");
        assertThat(newer).isGreaterThan(version);
        assertThat(saved()).extracting(StoredFile::getFileName).containsExactly("keep.pdf", "right.pdf");
        mvc.perform(get("/api/student/assessments/" + section.getId()).header("Authorization", token(ali.getUser())))
                .andExpect(jsonPath("$[0].submission.textAnswer").value("Now with an answer"))
                .andExpect(jsonPath("$[0].submission.version").value(newer))
                .andExpect(jsonPath("$[0].submission.canChange").value(true));

        // From an older screen: refused. A teacher grading the earlier version is refused the same way.
        send(put, path, ali.getUser(), fields).andExpect(status().isConflict());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/teacher/grade")
                .contentType("application/json").content("{\"submissionId\":" + work + ",\"score\":5,\"version\":" + version + "}")
                .header("Authorization", token(teacher.getUser()))).andExpect(status().isConflict());

        // Something must stay.
        String all = saved().stream().map(x -> x.getId().toString()).collect(java.util.stream.Collectors.joining(","));
        send(put, path, ali.getUser(), java.util.Map.of("version", newer.toString(), "removeFiles", all)).andExpect(status().isBadRequest());

        var again = java.util.Map.of("textAnswer", "x", "version", newer.toString());
        refusedWhen("update Assessment a set a.dueDate = {ts '2020-01-01 00:00:00'} where a.id = " + homework.getId(), path, again, "due date");
        em.createQuery("update Assessment a set a.dueDate = null where a.id = " + homework.getId()).executeUpdate();
        refusedWhen("update Submission s set s.status = 'GRADED', s.score = 5 where s.id = " + work, path, again, "graded");
    }

    private void refusedWhen(String update, String path, java.util.Map<String, String> fields, String why) throws Exception {
        f.flushAndClear();
        em.createQuery(update).executeUpdate();
        send(org.springframework.http.HttpMethod.PUT, path, ali.getUser(), fields).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(containsString(why)));
        mvc.perform(get("/api/student/assessments/" + section.getId()).header("Authorization", token(ali.getUser())))
                .andExpect(jsonPath("$[0].submission.canChange").value(false));
        f.flushAndClear();
    }

    private ResultActions send(org.springframework.http.HttpMethod method, String path, User user,
                               java.util.Map<String, String> fields, MockMultipartFile... files) throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart(method, path);
        for (MockMultipartFile x : files) {
            request.file(x);
        }
        fields.forEach(request::param);
        return mvc.perform(request.header("Authorization", token(user)));
    }

    private static Integer read(ResultActions result, String path) throws Exception {
        return com.jayway.jsonpath.JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }

    @Test
    void materialFilesAreForTheSection() throws Exception {
        var post = org.springframework.http.HttpMethod.POST;
        var put = org.springframework.http.HttpMethod.PUT;
        Student outsider = f.student("Outsider");
        var fields = java.util.Map.of("courseSectionId", section.getId().toString(), "title", "Week 1");
        send(post, "/api/teacher/materials", otherTeacher.getUser(), fields, file("a.pdf", PDF)).andExpect(status().isForbidden());
        ResultActions posted = send(post, "/api/teacher/materials", teacher.getUser(), fields, file("a.pdf", PDF), file("b.pdf", PDF))
                .andExpect(status().isOk());
        Integer material = read(posted, "$.materialId");
        Integer a = read(posted, "$.files[0].id");
        Integer version = read(posted, "$.version");
        f.flushAndClear();

        open(a, teacher.getUser()).andExpect(status().isOk()).andExpect(content().bytes(PDF));
        open(a, ali.getUser()).andExpect(status().isOk());
        for (User stranger : List.of(outsider.getUser(), otherTeacher.getUser(), admin)) {
            open(a, stranger).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/student/materials/" + section.getId()).header("Authorization", token(ali.getUser())))
                .andExpect(jsonPath("$[0].files[1].name").value("b.pdf"));

        // Taking one away and adding one counts as a change: the version an older screen has no longer works.
        String path = "/api/teacher/materials/" + material;
        var edit = java.util.Map.of("title", "Week 1", "version", version.toString(), "removeFiles", a.toString());
        send(put, path, otherTeacher.getUser(), edit).andExpect(status().isForbidden());
        ResultActions edited = send(put, path, teacher.getUser(), edit, file("c.pdf", PDF)).andExpect(status().isOk())
                .andExpect(jsonPath("$.files.length()").value(2))
                .andExpect(jsonPath("$.files[0].name").value("b.pdf"))
                .andExpect(jsonPath("$.files[1].name").value("c.pdf"));
        Integer newer = read(edited, "$.version");
        assertThat(newer).isGreaterThan(version);
        f.flushAndClear();
        assertThat(DbFixture.versionOf(em, com.educationalproject.studentlms.entity.Material.class, material)).isEqualTo(newer);
        send(put, path, teacher.getUser(), edit).andExpect(status().isConflict());
        open(a, teacher.getUser()).andExpect(status().isBadRequest());

        // Two are attached, so four more are too many; and a file of something else cannot be taken away here.
        var again = java.util.Map.of("title", "Week 1", "version", newer.toString());
        send(put, path, teacher.getUser(), again, file("1.pdf", PDF), file("2.pdf", PDF), file("3.pdf", PDF), file("4.pdf", PDF))
                .andExpect(status().isBadRequest());
        send(put, path, teacher.getUser(), java.util.Map.of("title", "Week 1", "version", newer.toString(), "removeFiles", a.toString()))
                .andExpect(status().isBadRequest());
        // An edit without files, as JSON, leaves them alone.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(path)
                        .contentType("application/json").content("{\"title\":\"Renamed\",\"version\":" + newer + "}")
                        .header("Authorization", token(teacher.getUser())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.files.length()").value(2));

        Integer c = read(edited, "$.files[1].id");
        f.flushAndClear(); // each real request has its own session
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(path)
                .header("Authorization", token(teacher.getUser()))).andExpect(status().isOk());
        f.flushAndClear();
        assertThat(em.find(StoredFile.class, c)).isNull();
        assertThat(em.find(com.educationalproject.studentlms.entity.StoredFileContent.class, c)).isNull();
    }

    @Test
    void examPapersAreForTheirTeacherAndTheAdmins() throws Exception {
        var post = org.springframework.http.HttpMethod.POST;
        Teacher colleague = f.teacher("Colleague");
        f.persist(new TeacherCourseSection(), t -> { t.setTeacher(colleague); t.setCourseSection(section); });
        User registrar = f.user("Registrar", User.Role.REGISTRAR);
        var fields = java.util.Map.of("courseSectionId", section.getId().toString(), "examType", "final");
        send(post, "/api/teacher/exams", teacher.getUser(), fields).andExpect(status().isBadRequest());
        Integer id = read(send(post, "/api/teacher/exams", teacher.getUser(), fields, file("final.docx", PDF))
                .andExpect(status().isOk()).andExpect(jsonPath("$.examType").value("FINAL")), "$.files[0].id");
        f.flushAndClear();

        open(id, teacher.getUser()).andExpect(status().isOk()).andExpect(content().bytes(PDF));
        open(id, admin).andExpect(status().isOk());
        for (User stranger : List.of(ali.getUser(), colleague.getUser(), otherTeacher.getUser(), registrar)) {
            open(id, stranger).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/admin/exams?status=PENDING").header("Authorization", token(admin)))
                .andExpect(jsonPath("$[*].files[?(@.id == " + id + ")].name").value("final.docx"));
    }

    @Test
    void aFileOfTheLargestSizeIsKeptWhole() throws Exception {
        byte[] big = new byte[StoredFileService.MAX_BYTES];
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
