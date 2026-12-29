package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.ExamRetakeViews.AllowRetakeRequest;
import com.educationalproject.studentlms.entity.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Taking only the final exam of a failed course again, against the configured database (rolled back). */
@SpringBootTest
@Transactional
class ExamRetakeDbTest {

    @Autowired ExamRetakeService retakes;
    @Autowired GradeSubmissionService gradeSubmissions;
    @Autowired TranscriptService transcripts;
    @Autowired StudentStatusService statuses;
    @Autowired RoleChangeService roles;
    @Autowired GradeCalculationService grades;
    @Autowired AssessmentService assessmentService;
    @Autowired EntityManager em;

    private DbFixture f;
    private Course course;
    private CourseSection section;
    private String teacher;
    private Student ali;
    private Enrollment enrollment;
    private Assessment homework, exam;

    /** Homework 7 of 10 (weight 60) and the final 2 of 10 (weight 40): 42 + 8 = 50, an F. */
    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        course = f.course("A");
        section = f.section(course, "A");
        Teacher t = f.teacher("Teacher");
        f.assign(t, section);
        teacher = t.getUser().getEmail();
        ali = f.student("Ali");
        enrollment = f.enroll(ali, section, "ACTIVE");
        homework = f.assessment(section, "Homework", "60");
        exam = f.assessment(section, "Final exam", "40");
        exam.setType(Assessment.AssessmentType.FINAL);
        DbFixture.loginAs(t.getUser());
        score(homework, "7");
        score(exam, "2");
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void theRetakeScoreChangesTheFinalGradeAndTheTranscript() {
        submit();
        var allowed = retakes.allow(enrollment.getId(), at(LocalDateTime.now().minusHours(1)));
        // 42 without the exam: 18 more, of 40 points for 10.
        assertThat(allowed.scoreToPass()).isEqualByComparingTo("4.5");
        assertThat(allowed.finalGrade()).isEqualByComparingTo("50");

        var graded = retakes.score(teacher, enrollment.getId(), new BigDecimal("4.5"));

        assertThat(graded.finalGrade()).isEqualByComparingTo("60");
        assertThat(graded.letterGrade()).isEqualTo("D");
        assertThat(graded.previousGrade()).isEqualByComparingTo("50");
        f.flushAndClear();
        var transcript = transcripts.getTranscriptById(ali.getId());
        assertThat(transcript.getCumulativeGpa()).isEqualByComparingTo("1.00");
        assertThat(transcript.getCourses()).singleElement().satisfies(c -> {
            assertThat(c.getLetterGrade()).isEqualTo("D");
            assertThat(c.getGradeBeforeRetake()).isEqualByComparingTo("50");
            assertThat(c.getLetterBeforeRetake()).isEqualTo("F");
        });
        assertThat(em.find(Student.class, ali.getId()).getCurrentGpa()).isEqualByComparingTo("1.00");
        assertThat(retakes.mine(ali.getUser().getEmail())).hasSize(1);

        // The only one; and submitting the grades again keeps it.
        assertThatThrownBy(() -> retakes.score(teacher, enrollment.getId(), BigDecimal.TEN)).hasMessage("This exam retake already has a score");
        assertThatThrownBy(() -> retakes.cancel(enrollment.getId())).hasMessage("This exam retake already has a score");
        gradeSubmissions.reopen(section.getId(), "check");
        gradeSubmissions.submit(teacher, section.getId());
        assertThat(em.find(Enrollment.class, enrollment.getId()).getFinalGrade()).isEqualByComparingTo("60");
    }

    @Test
    void onlyActiveStudentsRetakeAndAWaitingRetakeComesFirst() {
        submit();
        statuses.change(ali.getId(), "WITHDRAWN");
        f.flushAndClear();
        assertThatThrownBy(() -> retakes.allow(enrollment.getId(), at(LocalDateTime.now().minusHours(1))))
                .hasMessage("Only active students can retake an exam. Current status: withdrawn");
        statuses.change(ali.getId(), "ACTIVE");
        f.flushAndClear();
        retakes.allow(enrollment.getId(), at(LocalDateTime.now().minusHours(1)));

        assertThatThrownBy(() -> statuses.change(ali.getId(), "GRADUATED"))
                .hasMessageEndingWith("has an exam retake without a score. Cancel it first, or wait until it is graded.");
        var toRegistrar = new com.educationalproject.studentlms.dto.ChangeRoleRequest();
        toRegistrar.setRole("REGISTRAR");
        assertThatThrownBy(() -> roles.changeRole("someone@else.edu", ali.getUser().getId(), toRegistrar))
                .hasMessageContaining("has an exam retake without a score");

        retakes.score(teacher, enrollment.getId(), BigDecimal.TEN);
        statuses.change(ali.getId(), "GRADUATED");
        assertThat(com.educationalproject.studentlms.util.ServerMessages.translate("Ali Valiyev has an exam retake without a score."
                + " Cancel it first, or wait until it is graded.", "az")).startsWith("Ali Valiyev üçün");
    }

    @Test
    void aWorseRetakeChangesNothingAndAnAdminCanRemoveAWrongScore() {
        submit();
        retakes.allow(enrollment.getId(), at(LocalDateTime.now().minusHours(1)));
        assertThat(retakes.score(teacher, enrollment.getId(), BigDecimal.ONE).finalGrade()).isEqualByComparingTo("50");

        assertThat(retakes.removeScore(enrollment.getId()).score()).isNull();
        assertThat(retakes.score(teacher, enrollment.getId(), new BigDecimal("9")).finalGrade()).isEqualByComparingTo("78");
        var back = retakes.removeScore(enrollment.getId());
        assertThat(back.finalGrade()).isEqualByComparingTo("50");
        assertThat(back.letterGrade()).isEqualTo("F");
        assertThat(em.find(Student.class, ali.getId()).getCurrentGpa()).isEqualByComparingTo("0");

        retakes.cancel(enrollment.getId());
        em.flush();
        assertThat(retakes.ofSection(section.getId())).isEmpty();
    }

    @Test
    void correctedGradesUpdateTheRetake() {
        submit();
        retakes.allow(enrollment.getId(), at(LocalDateTime.now().minusHours(1)));
        retakes.score(teacher, enrollment.getId(), new BigDecimal("9"));
        gradeSubmissions.reopen(section.getId(), "check");
        // The retake's 9 points count as given, too.
        var smaller = new com.educationalproject.studentlms.dto.UpdateAssessmentRequest();
        smaller.setTitle("Final exam");
        smaller.setType("FINAL");
        smaller.setMaxPoints(new BigDecimal("8"));
        smaller.setWeight(new BigDecimal("40"));
        smaller.setVersion(em.find(Assessment.class, exam.getId()).getVersion());
        assertThatThrownBy(() -> assessmentService.updateAssessment(teacher, exam.getId(), smaller))
                .hasMessage("maxPoints cannot be below a score already given (9)");
        rescore(homework, "8");
        submit();

        assertThat(retakes.ofSection(section.getId())).singleElement().satisfies(r -> {
            assertThat(r.previousGrade()).isEqualByComparingTo("56"); // 48 + 8
            assertThat(r.finalGrade()).isEqualByComparingTo("84");    // 48 + 36
        });
    }

    @Test
    void aStudentWhoTurnsOutToHavePassedNeedsNoRetake() {
        submit();
        retakes.allow(enrollment.getId(), at(LocalDateTime.now().plusDays(1)));
        gradeSubmissions.reopen(section.getId(), "check");
        gradeSubmissions.submit(teacher, section.getId());
        assertThat(retakes.ofSection(section.getId())).hasSize(1); // still an F
        gradeSubmissions.reopen(section.getId(), "check");
        rescore(homework, "10");
        submit();
        assertThat(retakes.ofSection(section.getId())).isEmpty();
        assertThat(retakes.mine(ali.getUser().getEmail())).isEmpty();
    }

    @Test
    void anExamTheyNeverSatCanBeRetaken() {
        em.createQuery("delete from Submission s where s.assessment = :a").setParameter("a", exam).executeUpdate();
        submit();
        retakes.allow(enrollment.getId(), at(LocalDateTime.now().minusHours(1)));
        assertThat(retakes.score(teacher, enrollment.getId(), new BigDecimal("10")).finalGrade()).isEqualByComparingTo("82");
        var line = grades.studentViewGrade(ali.getUser().getEmail(), section.getId()).getBreakdown().stream()
                .filter(b -> b.getTitle().equals("Final exam")).findFirst().orElseThrow();
        assertThat(line.isRetake()).isTrue();
        assertThat(line.getScore()).isEqualByComparingTo("10");
    }

    @Test
    void onlyForStudentsWhoFailedAndCouldStillPass() {
        AllowRetakeRequest tomorrow = at(LocalDateTime.now().plusDays(1));
        assertThatThrownBy(() -> retakes.allow(enrollment.getId(), tomorrow))
                .hasMessage("Final grades for this section have not been submitted");
        Student vali = f.student("Vali"), low = f.student("Low");
        Enrollment passed = f.enroll(vali, section, "ACTIVE"), hopeless = f.enroll(low, section, "ACTIVE");
        score(vali, homework, "10");
        score(low, homework, "3");
        submit();

        assertThatThrownBy(() -> retakes.allow(passed.getId(), tomorrow))
                .hasMessage("Only a student who failed the course can retake its exam");
        assertThatThrownBy(() -> retakes.allow(hopeless.getId(), tomorrow))
                .hasMessage("Even full marks in the exam would give only 58; the student must take the course again");
        CourseSection again = f.section(course, "B");
        Enrollment repeat = f.enroll(ali, again, "ACTIVE");
        f.flushAndClear();
        assertThatThrownBy(() -> retakes.allow(enrollment.getId(), tomorrow))
                .hasMessage("The student is already taking this course again");
        em.find(Enrollment.class, repeat.getId()).setStatus("DROPPED");
        retakes.allow(enrollment.getId(), tomorrow);
        assertThatThrownBy(() -> retakes.allow(enrollment.getId(), tomorrow))
                .hasMessage("This student already has an exam retake in this course");
    }

    @Test
    void theTeacherOfTheSectionGradesItAfterTheExam() {
        submit();
        retakes.allow(enrollment.getId(), at(LocalDateTime.now().plusDays(1)));
        assertThatThrownBy(() -> retakes.score(teacher, enrollment.getId(), BigDecimal.ONE)).hasMessage("This exam has not taken place yet");
        String other = f.teacher("Other").getUser().getEmail();
        assertThatThrownBy(() -> retakes.score(other, enrollment.getId(), BigDecimal.ONE)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> retakes.ofTaughtSection(other, section.getId())).isInstanceOf(SecurityException.class);
        retakes.cancel(enrollment.getId());
        em.flush();
        retakes.allow(enrollment.getId(), at(LocalDateTime.now().minusHours(1)));
        assertThatThrownBy(() -> retakes.score(teacher, enrollment.getId(), new BigDecimal("10.5"))).hasMessage("Score must be between 0 and 10");
    }

    @Test
    void theSectionNeedsOneFinalExam() {
        exam.setType(Assessment.AssessmentType.QUIZ);
        submit();
        assertThatThrownBy(() -> retakes.allow(enrollment.getId(), at(LocalDateTime.now())))
                .hasMessage("An exam retake needs exactly one assessment of the type Final in the section; it has 0");
    }

    private void submit() {
        f.flushAndClear();
        gradeSubmissions.submit(teacher, section.getId());
        f.flushAndClear();
    }

    private static AllowRetakeRequest at(LocalDateTime when) {
        return new AllowRetakeRequest(when, "Room 101");
    }

    private void rescore(Assessment a, String points) {
        em.flush();
        em.createQuery("update Submission s set s.score = :p where s.assessment = :a").setParameter("p", new BigDecimal(points))
                .setParameter("a", a).executeUpdate();
        em.clear();
    }

    private void score(Assessment a, String points) {
        score(ali, a, points);
    }

    private void score(Student st, Assessment a, String points) {
        f.persist(new Submission(), s -> {
            s.setStudent(st);
            s.setAssessment(a);
            s.setStatus("GRADED");
            s.setScore(new BigDecimal(points));
        });
    }
}
