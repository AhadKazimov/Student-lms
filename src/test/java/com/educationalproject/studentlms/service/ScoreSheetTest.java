package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Uploading an assessment's scores over HTTP through the real security rules, against the configured MySQL database, in a
 * transaction that is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ScoreSheetTest {

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired JwtService jwt;

    DbFixture f;
    Teacher teacher;
    Teacher stranger;
    CourseSection section;
    Assessment quiz;
    Submission ali;
    Submission leyla;
    String aliNo;
    String leylaNo;
    String idleNo;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        teacher = f.teacher("Teacher");
        stranger = f.teacher("Stranger");
        section = f.section(f.course("101"), "A");
        f.assign(teacher, section);
        quiz = f.assessment(section, "Quiz", "10");
        quiz.setMaxPoints(new BigDecimal("100.00"));
        aliNo = number("Ali", "A");
        leylaNo = number("Leyla", "L");
        idleNo = number("Idle", "I");
        ali = work(aliNo, null, null);
        leyla = work(leylaNo, "70", "Good");
        f.flushAndClear();
    }

    private String number(String name, String prefix) {
        Student s = f.student(name);
        String number = prefix + "-" + System.nanoTime();
        s.getUser().setUniversityNumber(number);
        f.enroll(s, section, "ACTIVE");
        em.flush();
        return number;
    }

    private Submission work(String number, String score, String feedback) {
        Student s = em.createQuery("select s from Student s where s.user.universityNumber = :n", Student.class)
                .setParameter("n", number).getSingleResult();
        return f.persist(new Submission(), x -> {
            x.setAssessment(quiz);
            x.setStudent(s);
            x.setTextAnswer("answer");
            x.setSubmittedAt(LocalDateTime.now());
            x.setStatus(score == null ? "SUBMITTED" : "GRADED");
            x.setScore(score == null ? null : new BigDecimal(score));
            x.setFeedback(feedback);
        });
    }

    private String token(User u) {
        return "Bearer " + jwt.generateToken(u.getEmail(), u.getRole().name(), null);
    }

    private ResultActions check(Teacher by, String csv) throws Exception {
        f.flushAndClear();
        return mvc.perform(multipart("/api/teacher/assessments/" + quiz.getId() + "/scores/check")
                .file(new MockMultipartFile("file", "scores.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                .header("Authorization", token(by.getUser())));
    }

    private ResultActions save(Teacher by, String scores) throws Exception {
        f.flushAndClear();
        return mvc.perform(post("/api/teacher/assessments/" + quiz.getId() + "/scores").contentType(MediaType.APPLICATION_JSON)
                .content("{\"scores\":[" + scores + "]}").header("Authorization", token(by.getUser())));
    }

    private static String score(Submission s, String score, int version) {
        return "{\"submissionId\":" + s.getId() + ",\"score\":" + score + ",\"feedback\":\"ok\",\"version\":" + version + "}";
    }

    private Submission now(Submission s) {
        f.flushAndClear();
        return em.find(Submission.class, s.getId());
    }

    @Test
    void theCheckSaysWhatEachRowWouldDoAndSavesNothing() throws Exception {
        // As Excel in Azerbaijani or Russian saves it, with a column of the teacher's own.
        check(teacher, "\uFEFFUniversityNumber;Name;Score;Feedback;Bonus\r\n"
                + aliNo.toLowerCase() + ";Ali;8,5;Well done;x\r\n" + leylaNo + ";Leyla;90;;\r\n" + idleNo + ";Idle;50;;\r\n")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[*].outcome", contains("NEW", "CHANGED", "NEW")))
                .andExpect(jsonPath("$.rows[*].row", contains(2, 3, 4)))
                .andExpect(jsonPath("$.rows[2].submissionId").isEmpty()).andExpect(jsonPath("$.rows[2].studentId").isNumber())
                .andExpect(jsonPath("$.rows[0].score").value(8.5)).andExpect(jsonPath("$.rows[0].feedback").value("Well done"))
                .andExpect(jsonPath("$.rows[1].oldScore").value(70.0))
                // An empty cell keeps the comment that is there.
                .andExpect(jsonPath("$.rows[1].feedback").value("Good"));
        check(teacher, "universityNumber,score\n" + leylaNo + ",70\n" + aliNo + ",\n")
                .andExpect(jsonPath("$.rows[*].outcome", contains("SAME", "NO_SCORE")));
        assertThat(now(ali).getStatus()).isEqualTo("SUBMITTED");
        assertThat(now(leyla).getScore()).isEqualByComparingTo("70");
    }

    @Test
    void theCheckNamesTheProblems() throws Exception {
        check(teacher, "universityNumber,score\nnobody,5\n" + aliNo + ",abc\n" + leylaNo + ",101\n" + idleNo + ",-1\n" + aliNo + ",5\n,5\n")
                .andExpect(jsonPath("$.rows[*].message", contains("No student of this section has the number nobody",
                        "The score is not a number: abc", "score cannot exceed the assessment's max points (100.00)",
                        "score cannot be negative", "The same student is also in row 3", "universityNumber is required")));
        check(teacher, "number,score\n1,5\n").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Missing column \"universityNumber\"."));
        check(teacher, "universityNumber,score\n").andExpect(status().isBadRequest());
        check(stranger, "universityNumber,score\n" + aliNo + ",5\n").andExpect(status().isForbidden());
    }

    @Test
    void savingGradesThemAllAndLogsEach() throws Exception {
        save(stranger, score(ali, "88", 0)).andExpect(status().isForbidden());
        save(teacher, "").andExpect(status().isBadRequest());

        save(teacher, score(ali, "88", 0) + "," + score(leyla, "91.5", 0)).andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(2));
        assertThat(now(ali).getStatus()).isEqualTo("GRADED");
        assertThat(now(ali).getScore()).isEqualByComparingTo("88");
        assertThat(now(leyla).getScore()).isEqualByComparingTo("91.5");
        assertThat(em.createQuery("select a.action from AuditEntry a where a.entityType = 'submission' and a.entityId in (:a, :l) order by a.id",
                String.class).setParameter("a", ali.getId()).setParameter("l", leyla.getId()).getResultList())
                .containsExactly("GRADE_GIVEN", "GRADE_CHANGED");
    }

    @Test
    void aGradeChangedSinceTheCheckIsNotOverwritten() throws Exception {
        save(teacher, score(leyla, "75", 0)).andExpect(status().isOk());
        save(teacher, score(leyla, "10", 0)).andExpect(status().isConflict());
        assertThat(now(leyla).getScore()).isEqualByComparingTo("75");
    }

    private Integer studentId(String number) {
        return em.createQuery("select s.id from Student s where s.user.universityNumber = :n", Integer.class)
                .setParameter("n", number).getSingleResult();
    }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, User by, String json) throws Exception {
        f.flushAndClear();
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json).header("Authorization", token(by)));
    }

    @Test
    void aStudentWhoHandedNothingInCanBeGraded() throws Exception {
        Integer idle = studentId(idleNo);
        String grade = "{\"assessmentId\":" + quiz.getId() + ",\"studentId\":" + idle + ",\"score\":80,\"feedback\":\"On paper\"}";
        send(post("/api/teacher/grade"), stranger.getUser(), grade).andExpect(status().isForbidden());
        send(post("/api/teacher/grade"), teacher.getUser(), grade.replace("80", "101")).andExpect(status().isBadRequest());
        send(post("/api/teacher/grade"), teacher.getUser(), grade).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GRADED")).andExpect(jsonPath("$.submittedAt").isEmpty())
                .andExpect(jsonPath("$.late").value(false));
        // Graded already: a second teacher's page is out of date.
        send(post("/api/teacher/grade"), teacher.getUser(), grade).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));

        // Counted apart from handed-in work, of which one paper still waits.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/teacher/sections/" + section.getId() + "/assessments")
                        .header("Authorization", token(teacher.getUser())))
                .andExpect(jsonPath("$.assessments[0].submitted").value(2)).andExpect(jsonPath("$.assessments[0].graded").value(1))
                .andExpect(jsonPath("$.assessments[0].gradedWithoutWork").value(1));

        User student = em.createQuery("select u from Student s join s.user u where s.id = :s", User.class).setParameter("s", idle).getSingleResult();
        String work = "{\"assessmentId\":" + quiz.getId() + ",\"textAnswer\":\"late\"}";
        send(post("/api/student/submit"), student, work).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Your teacher has already graded this assessment. Ask them if you still need to hand in work"));

        // Taken back, the student can hand work in again; a grade for handed-in work cannot be taken back.
        Integer id = em.createQuery("select s.id from Submission s where s.student.id = :s", Integer.class).setParameter("s", idle).getSingleResult();
        String remove = "/api/teacher/grade/" + id + "?version=";
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(remove + "0"), stranger.getUser(), "").andExpect(status().isForbidden());
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(remove + "7"), teacher.getUser(), "").andExpect(status().isConflict());
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(remove + "0"), teacher.getUser(), "").andExpect(status().isNoContent());
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/teacher/grade/" + leyla.getId() + "?version=0"), teacher.getUser(), "")
                .andExpect(status().isConflict());
        send(post("/api/student/submit"), student, work).andExpect(status().isOk());
        assertThat(em.createQuery("select a.action from AuditEntry a where a.entityType = 'submission' and a.entityId = :i order by a.id", String.class)
                .setParameter("i", id).getResultList()).containsExactly("GRADE_GIVEN", "GRADE_REMOVED");
    }

    @Test
    void aSheetGradesStudentsWhoHandedNothingInButNotThoseWhoLeft() throws Exception {
        Integer idle = studentId(idleNo);
        save(teacher, "{\"studentId\":" + idle + ",\"score\":60}").andExpect(status().isOk());
        assertThat(em.createQuery("select s.score from Submission s where s.student.id = :s and s.assessment.id = :a", BigDecimal.class)
                .setParameter("s", idle).setParameter("a", quiz.getId()).getSingleResult()).isEqualByComparingTo("60");

        Student gone = f.student("Gone");
        gone.getUser().setUniversityNumber("G-" + gone.getId());
        f.enroll(gone, section, "DROPPED");
        check(teacher, "universityNumber,score\nG-" + gone.getId() + ",5\n" + idleNo + ",60\n")
                .andExpect(jsonPath("$.rows[*].outcome", contains("NOT_IN_SECTION", "SAME")));
        save(teacher, "{\"studentId\":" + gone.getId() + ",\"score\":5}").andExpect(status().isBadRequest());
    }

    @Test
    void workOfAnotherAssessmentIsRefused() throws Exception {
        Assessment other = f.assessment(section, "Other", "10");
        em.flush();
        Integer mine = quiz.getId();
        quiz = other;
        save(teacher, score(ali, "5", 0)).andExpect(status().isBadRequest());
        assertThat(mine).isNotEqualTo(other.getId());
    }
}
