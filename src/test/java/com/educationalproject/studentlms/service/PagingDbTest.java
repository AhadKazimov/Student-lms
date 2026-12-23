package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AdminViews.DashboardView;
import com.educationalproject.studentlms.dto.AdminViews.SectionView;
import com.educationalproject.studentlms.dto.AdminViews.UserView;
import com.educationalproject.studentlms.dto.ConversationResponse;
import com.educationalproject.studentlms.dto.MessageResponse;
import com.educationalproject.studentlms.dto.PageView;
import com.educationalproject.studentlms.entity.Conversation;
import com.educationalproject.studentlms.entity.ConversationParticipant;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Message;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The paged lists against MySQL: complete, stable order across pages, the filters, and the limits. Each test runs in
 * a transaction that is rolled back. Names carry a random tag, so the filters keep other data out.
 */
@SpringBootTest
@Transactional
class PagingDbTest {

    @Autowired AdminCatalogService catalog;
    @Autowired AdminAcademicService academic;
    @Autowired StudentCourseService studentCourses;
    @Autowired MessagingService messaging;
    @Autowired EntityManager em;

    DbFixture f;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
    }

    @Test
    void usersComeInPagesWithNothingRepeatedOrLeftOut() {
        List<Integer> made = new ArrayList<>();
        for (String name : List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo")) {
            made.add(f.user(name, User.Role.STUDENT).getId());
        }
        f.flushAndClear();

        PageView<UserView> first = catalog.users(null, f.tag, 0, 2);
        PageView<UserView> second = catalog.users(null, f.tag, 1, 2);
        PageView<UserView> last = catalog.users(null, f.tag, 2, 2);

        assertThat(first.total()).isEqualTo(5);
        assertThat(first.size()).isEqualTo(2);
        assertThat(last.page()).isEqualTo(2);
        List<Integer> seen = new ArrayList<>();
        for (PageView<UserView> p : List.of(first, second, last)) {
            p.items().forEach(u -> seen.add(u.id()));
        }
        // By last name: Alpha, Bravo, Charlie, Delta, Echo.
        assertThat(seen).containsExactlyElementsOf(made);
        assertThat(catalog.users(null, f.tag, 3, 2).items()).isEmpty();
    }

    @Test
    void impossiblePagesAndSizesAreRefused() {
        assertThatThrownBy(() -> catalog.users(null, null, -1, null)).hasMessage("page must be 0 or more");
        assertThatThrownBy(() -> catalog.courses(null, null, 0)).hasMessage("size must be between 1 and 200");
        assertThatThrownBy(() -> catalog.courses(null, null, 201)).hasMessage("size must be between 1 and 200");
        assertThat(catalog.courses(null, null, null).size()).isEqualTo(50);
    }

    @Test
    void coursesAreSearchedByCodeOrName() {
        f.course("MATH");
        f.course("PHYS");
        f.flushAndClear();

        assertThat(catalog.courses(f.tag, null, null).total()).isEqualTo(2);
        assertThat(catalog.courses(f.tag + "ma", null, null).items()).extracting(c -> c.courseCode())
                .containsExactly("T" + f.tag + "MATH");
    }

    @Test
    void sectionsFilterByTeacherAndSearchNewestSemesterFirst() {
        Semester spring = f.persist(new Semester(), s -> {
            s.setAcademicYear(f.year);
            s.setName("Spring " + f.tag);
            s.setStartDate(LocalDate.of(2027, 2, 1));
            s.setEndDate(LocalDate.of(2027, 6, 1));
        });
        Course cs = f.course("CS");
        CourseSection fallA = f.section(cs, "A");
        CourseSection springA = f.persist(new CourseSection(), s -> {
            s.setCourse(cs);
            s.setSemester(spring);
            s.setSectionCode("A");
            s.setCapacity(30);
            s.setStatus("ACTIVE");
        });
        CourseSection fallB = f.section(f.course("MA"), "B");
        Teacher nigar = f.teacher("Huseynova");
        f.assign(nigar, fallB);
        f.flushAndClear();

        assertThat(catalog.sections(null, null, null, f.tag, null, null).items()).extracting(SectionView::id)
                .containsExactly(springA.getId(), fallA.getId(), fallB.getId());
        assertThat(catalog.sections(null, null, nigar.getId(), null, null, null).items()).extracting(SectionView::id)
                .containsExactly(fallB.getId());
        assertThat(catalog.sections(null, null, null, f.tag + "MA-b", null, null).items()).extracting(SectionView::id)
                .containsExactly(fallB.getId());
        assertThat(catalog.section(fallB.getId()).teachers()).extracting(t -> t.id()).containsExactly(nigar.getId());
        assertThatThrownBy(() -> catalog.section(-1)).hasMessage("Course section not found: -1");
    }

    @Test
    void aSectionsEnrollmentsComeByStudentName() {
        CourseSection a = f.section(f.course("CS"), "A");
        Student zed = f.student("Zeynalov");
        Student ali = f.student("Aliyev");
        f.enroll(zed, a, "ACTIVE");
        f.enroll(ali, a, "DROPPED");
        f.flushAndClear();

        var page = academic.sectionEnrollments(a.getId(), 0, 1);

        assertThat(page.total()).isEqualTo(2);
        assertThat(page.items()).extracting(e -> e.studentId()).containsExactly(ali.getId());
        assertThat(academic.sectionEnrollments(a.getId(), 1, 1).items()).extracting(e -> e.studentId())
                .containsExactly(zed.getId());
    }

    @Test
    void theDashboardCountsEverythingButListsOnlyTheFirstFew() {
        long studentsBefore = catalog.dashboard(f.fall.getId()).activeStudents();
        f.student("Active");
        Student gone = f.student("Gone");
        gone.getUser().setIsActive(false);
        Course cs = f.course("CS");
        for (int i = 0; i < 12; i++) {
            f.section(cs, "S" + i);
        }
        CourseSection cancelled = f.section(cs, "X");
        cancelled.setStatus("CANCELLED");
        f.flushAndClear();

        DashboardView d = catalog.dashboard(f.fall.getId());

        assertThat(d.sections()).isEqualTo(12);
        assertThat(d.withoutTeacherCount()).isEqualTo(12);
        assertThat(d.withoutTeacher()).hasSize(AdminCatalogService.DASHBOARD_LIST);
        assertThat(d.nearlyFullCount()).isZero();
        // Only accounts that can log in count; the test database may hold no one else.
        assertThat(d.activeStudents()).isEqualTo(studentsBefore + 1);
    }

    @Test
    void studentsSeeOnlyActiveSectionsAndCanSearchThem() {
        Student ali = f.student("Aliyev");
        f.section(f.course("CS"), "A");
        CourseSection closed = f.section(f.course("MA"), "A");
        closed.setStatus("CANCELLED");
        f.flushAndClear();

        var open = studentCourses.openSections(ali.getUser().getEmail(), f.fall.getId(), null, false, null, null);

        assertThat(open.total()).isEqualTo(1);
        assertThat(open.items().get(0).courseCode()).isEqualTo("T" + f.tag + "CS");
        assertThat(studentCourses.openSections(ali.getUser().getEmail(), f.fall.getId(), "nothing-like-it", false, null, null)
                .items()).isEmpty();
    }

    @Test
    void conversationsComeByLatestActivityAndMessagesGoBackById() {
        User me = f.user("Me", User.Role.STUDENT);
        User old = f.user("Old", User.Role.TEACHER);
        User recent = f.user("Recent", User.Role.TEACHER);
        Conversation quiet = conversation(me, old, LocalDateTime.of(2026, 12, 1, 9, 0));
        Conversation busy = conversation(me, recent, LocalDateTime.of(2026, 11, 1, 9, 0));
        List<Message> sent = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            int n = i;
            sent.add(f.persist(new Message(), m -> {
                m.setConversation(busy);
                m.setSender(n % 2 == 0 ? me : recent);
                m.setMessageText("message " + n);
                m.setSentAt(LocalDateTime.of(2026, 12, 5, 10, n));
                m.setIsRead(false);
            }));
        }
        f.flushAndClear();

        List<ConversationResponse> mine = messaging.getMyConversations(me.getEmail(), null, null).items();
        // The busy one had a message on 5 December; the quiet one was only created on 1 December.
        assertThat(mine).extracting(ConversationResponse::getConversationId).containsExactly(busy.getId(), quiet.getId());

        var newest = messaging.getMessages(me.getEmail(), busy.getId(), null, 2);
        assertThat(newest.items()).extracting(MessageResponse::getMessageText).containsExactly("message 4", "message 5");
        assertThat(newest.hasOlder()).isTrue();
        var older = messaging.getMessages(me.getEmail(), busy.getId(), sent.get(3).getId(), 10);
        assertThat(older.items()).extracting(MessageResponse::getMessageText)
                .containsExactly("message 1", "message 2", "message 3");
        assertThat(older.hasOlder()).isFalse();
    }

    private Conversation conversation(User a, User b, LocalDateTime created) {
        Conversation c = f.persist(new Conversation(), x -> x.setCreatedAt(created));
        f.persist(new ConversationParticipant(), p -> { p.setConversation(c); p.setUser(a); });
        f.persist(new ConversationParticipant(), p -> { p.setConversation(c); p.setUser(b); });
        return c;
    }
}
