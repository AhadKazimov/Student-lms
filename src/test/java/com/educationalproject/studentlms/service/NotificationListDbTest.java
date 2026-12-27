package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.CreateAssessmentRequest;
import com.educationalproject.studentlms.dto.SendMessageRequest;
import com.educationalproject.studentlms.dto.StartConversationRequest;
import com.educationalproject.studentlms.dto.SubmitExamRequest;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.EmailOptOut;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.entity.UserNotification;
import com.educationalproject.studentlms.mail.DueSoonReminders;
import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import com.educationalproject.studentlms.repository.EmailOutboxRepository;
import com.educationalproject.studentlms.repository.UserNotificationRepository;
import com.educationalproject.studentlms.service.NotificationListService.NotificationView;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The notifications list in the app, with email off (the default), against MySQL, rolled back. */
@SpringBootTest(properties = "app.mail.enabled=false")
@Transactional
class NotificationListDbTest {

    @Autowired EntityManager em;
    @Autowired NotificationListService list;
    @Autowired UserNotificationRepository rows;
    @Autowired EmailOutboxRepository outbox;
    @Autowired Notifications notifications;
    @Autowired AssessmentService assessments;
    @Autowired DueSoonReminders reminders;
    @Autowired ExamSubmissionService exams;
    @Autowired MessagingService messaging;
    @Autowired GradeSubmissionService gradeSubmissions;
    @Autowired PrerequisiteService prerequisites;
    @Autowired AdminAcademicService academic;

    DbFixture f;
    Teacher nigar;
    CourseSection a;
    Student ali;
    Student leyla;
    Student dropped;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        nigar = f.teacher("Huseynova");
        a = f.section(f.course("CS"), "A");
        f.assign(nigar, a);
        ali = f.student("Aliyev");
        leyla = f.student("Mammadova");
        dropped = f.student("Gone");
        f.enroll(ali, a, "ACTIVE");
        f.enroll(leyla, a, "ACTIVE");
        f.enroll(dropped, a, "DROPPED");
        DbFixture.loginAs(nigar.getUser());
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private static String email(Student s) {
        return s.getUser().getEmail();
    }

    private List<NotificationView> of(Student s, String lang) {
        em.flush();
        em.clear();
        return list.list(email(s), lang, null, null).items();
    }

    @Test
    void aNewAssessmentIsInTheListWithEmailOffAndInTheReadersLanguage() {
        long queued = outbox.count();
        // Turning the email off does not take it out of the list.
        em.persist(new EmailOptOut(ali.getUser().getId(), EmailKind.NEW_ASSESSMENT.name()));
        CreateAssessmentRequest r = new CreateAssessmentRequest();
        r.setCourseSectionId(a.getId());
        r.setTitle("Quiz 1");
        r.setType("QUIZ");
        r.setMaxPoints(new BigDecimal("10"));
        r.setWeight(new BigDecimal("20"));
        assessments.createAssessment(nigar.getUser().getEmail(), r);

        String code = a.getCourse().getCourseCode();
        assertThat(of(ali, "en")).singleElement().satisfies(n -> {
            assertThat(n.title()).isEqualTo("New assessment: Quiz 1 (" + code + ")");
            assertThat(n.path()).startsWith("/courses/" + a.getId());
            assertThat(n.read()).isFalse();
        });
        assertThat(of(ali, "az")).singleElement()
                .satisfies(n -> assertThat(n.title()).isEqualTo("Yeni tapşırıq: Quiz 1 (" + code + ")"));
        assertThat(of(leyla, "en")).hasSize(1);
        assertThat(of(dropped, "en")).isEmpty();
        assertThat(outbox.count()).as("no email").isEqualTo(queued);
    }

    @Test
    void readingIsOnlyForYourOwnAndNeverCoversWhatCameLater() {
        for (String day : List.of("1", "2", "3")) {
            notifications.send(ali.getUser(), EmailKind.ABSENT, "Day " + day, "t", "/attendance");
        }
        List<NotificationView> all = of(ali, "en");
        assertThat(all).extracting(NotificationView::title).containsExactly("Day 3", "Day 2", "Day 1");
        assertThat(list.unread(email(ali))).isEqualTo(3);
        assertThat(list.unread(email(leyla))).isZero();

        list.markRead(email(leyla), all.get(0).id());
        list.markAllRead(email(leyla), all.get(0).id());
        assertThat(list.unread(email(ali))).as("someone else's request").isEqualTo(3);

        // Ali saw up to day 2; day 3 arrived since.
        list.markAllRead(email(ali), all.get(1).id());
        assertThat(of(ali, "en")).extracting(NotificationView::read).containsExactly(false, true, true);
        list.markRead(email(ali), all.get(0).id());
        assertThat(list.unread(email(ali))).isZero();
        assertThatThrownBy(() -> list.markAllRead(email(ali), null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("upTo");
    }

    @Test
    void loginCodesAndMessagesStayOut() {
        notifications.sendCode(ali.getUser(), "ABCD-EFGH-JKMN", LocalDateTime.now().plusDays(1));
        notifications.send(ali.getUser(), EmailKind.NEW_MESSAGE, "s", "t", "/messages/1");
        assertThat(of(ali, "en")).isEmpty();
    }

    @Test
    void dueSoonIsToldOnceWithEmailOff() {
        Assessment soon = f.assessment(a, "Essay", "30");
        soon.setDueDate(LocalDateTime.now().plusHours(10));
        em.flush();
        reminders.remind();
        reminders.remind();
        assertThat(of(ali, "en")).singleElement().satisfies(n -> assertThat(n.title()).startsWith("Due soon: Essay"));
    }

    // ---------- the office ----------

    private List<NotificationView> of(User u, String lang) {
        em.flush();
        em.clear();
        return list.list(u.getEmail(), lang, null, null).items();
    }

    @Test
    void aNewExamPaperIsToldToAdminsOnly() {
        User admin = f.user("Admin", User.Role.ADMIN), registrar = f.user("Office", User.Role.REGISTRAR);
        SubmitExamRequest r = new SubmitExamRequest();
        r.setCourseSectionId(a.getId());
        r.setExamType("midterm");
        r.setFileUrl("https://files.example.test/midterm.pdf");
        exams.submit(nigar.getUser().getEmail(), r);

        String code = a.getCourse().getCourseCode();
        assertThat(of(admin, "en")).singleElement().satisfies(n -> {
            assertThat(n.title()).isEqualTo("Exam paper to review: " + code);
            assertThat(n.text()).startsWith("Test Huseynova sent a MIDTERM exam paper for " + code);
            assertThat(n.path()).isEqualTo("/admin/exams");
        });
        assertThat(of(admin, "az")).singleElement().satisfies(n -> {
            assertThat(n.title()).isEqualTo("Yoxlanılacaq imtahan sualları: " + code);
            assertThat(n.text()).contains("(aralıq)");
        });
        assertThat(of(registrar, "en")).isEmpty();
        assertThat(of(nigar.getUser(), "en")).isEmpty();
    }

    @Test
    void aReportedMessageIsToldOnceWithoutItsText() {
        User admin = f.user("Admin", User.Role.ADMIN);
        StartConversationRequest start = new StartConversationRequest();
        start.setRecipientId(nigar.getUser().getId());
        Integer conversation = messaging.startConversation(email(ali), start).getConversationId();
        SendMessageRequest m = new SendMessageRequest();
        m.setMessageText("Something rude");
        Integer message = messaging.sendMessage(email(ali), conversation, m).getMessageId();
        messaging.reportMessage(nigar.getUser().getEmail(), message, "It is rude");
        messaging.reportMessage(nigar.getUser().getEmail(), message, "It is rude");

        assertThat(of(admin, "en")).singleElement().satisfies(n -> {
            assertThat(n.title()).isEqualTo("A message was reported");
            assertThat(n.text()).doesNotContain("rude").doesNotContain("Aliyev").doesNotContain("Huseynova");
            assertThat(n.path()).isEqualTo("/admin/messages");
        });
    }

    @Test
    void failingOrLeavingARequiredCourseIsToldToTheOffice() {
        User admin = f.user("Admin", User.Role.ADMIN), registrar = f.user("Office", User.Role.REGISTRAR);
        Course next = f.course("NEXT");
        prerequisites.add(next.getId(), a.getCourse().getId());
        CourseSection later = f.section(next, "B");
        later.setSemester(f.persist(new Semester(), s -> {
            s.setAcademicYear(f.year);
            s.setName("Next " + f.tag);
            s.setStartDate(f.fall.getStartDate().plusMonths(5));
            s.setEndDate(f.fall.getStartDate().plusMonths(9));
        }));
        Student passes = f.student("Passes"), leaves = f.student("Leaves");
        f.enroll(passes, a, "ACTIVE");
        Enrollment left = f.enroll(leaves, a, "ACTIVE");
        // Leyla fails too, but is in no later course: she is not counted.
        f.enroll(ali, later, "ACTIVE");
        f.enroll(passes, later, "ACTIVE");
        f.enroll(leaves, later, "ACTIVE");
        Assessment exam = f.assessment(a, "Final", "100");
        for (Student s : List.of(ali, leyla, passes)) {
            f.persist(new Submission(), x -> {
                x.setStudent(s);
                x.setAssessment(exam);
                x.setTextAnswer("answer");
                x.setSubmittedAt(LocalDateTime.of(2026, 9, 19, 10, 0));
                x.setScore(s == passes ? exam.getMaxPoints() : BigDecimal.ONE);
                x.setStatus("GRADED");
            });
        }
        em.flush();
        em.clear();
        assertThat(of(registrar, "en")).isEmpty();

        academic.dropEnrollment(left.getId());
        String course = a.getCourse().getCourseCode() + " " + a.getCourse().getCourseName();
        assertThat(of(registrar, "en")).singleElement().satisfies(n -> {
            assertThat(n.title()).isEqualTo("Required course not passed: " + course);
            assertThat(n.text()).contains("who did not pass it: 1.").doesNotContain("Leaves");
            assertThat(n.path()).isEqualTo("/admin/failed-prerequisites");
        });

        gradeSubmissions.submit(nigar.getUser().getEmail(), a.getId());
        assertThat(of(registrar, "en")).as("Ali only").hasSize(2)
                .allSatisfy(n -> assertThat(n.text()).contains("who did not pass it: 1."));
        assertThat(of(admin, "en")).hasSize(2);

        // Submitted again with the same result: not told twice.
        DbFixture.loginAs(admin);
        gradeSubmissions.reopen(a.getId(), "A typo");
        DbFixture.loginAs(nigar.getUser());
        gradeSubmissions.submit(nigar.getUser().getEmail(), a.getId());
        assertThat(of(registrar, "ru")).hasSize(2)
                .allSatisfy(n -> assertThat(n.title()).isEqualTo("Не сдан обязательный курс: " + course));
    }

    @Test
    void oldOnesAreDeleted() {
        notifications.send(ali.getUser(), EmailKind.ABSENT, "Old", "t", "/attendance");
        notifications.send(ali.getUser(), EmailKind.ABSENT, "New", "t", "/attendance");
        em.flush();
        UserNotification old = rows.findAll().stream()
                .filter(n -> n.getUserId().equals(ali.getUser().getId()) && n.getTitle().equals("Old")).findFirst().orElseThrow();
        old.setCreatedAt(LocalDateTime.now().minusDays(181));
        em.flush();
        list.deleteOld();
        assertThat(of(ali, "en")).extracting(NotificationView::title).containsExactly("New");
    }
}
