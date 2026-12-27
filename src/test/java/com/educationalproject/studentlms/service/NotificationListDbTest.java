package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.CreateAssessmentRequest;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.EmailOptOut;
import com.educationalproject.studentlms.entity.Student;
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
