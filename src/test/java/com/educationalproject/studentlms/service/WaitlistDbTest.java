package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.UpdateSectionRequest;
import com.educationalproject.studentlms.entity.Classroom;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Waitlists: who may join, the order, and seats opening (a student's drop, an admin's drop, more capacity) filled
 * from the queue at once. Against the configured MySQL database, in a transaction rolled back.
 */
@SpringBootTest
@Transactional
class WaitlistDbTest {

    @Autowired WaitlistService waitlist;
    @Autowired StudentEnrollmentService enrollments;
    @Autowired StudentCourseService courses;
    @Autowired SubmissionService submissions;
    @Autowired AdminAcademicService academic;
    @Autowired EntityManager em;
    @Autowired Clock clock;

    DbFixture f;
    CourseSection full;
    Student inside;
    Student first;
    Student second;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        // Students may still drop this term.
        em.find(Semester.class, f.fall.getId()).setDropDeadline(LocalDate.now(clock));
        full = f.section(f.course("FULL"), "A");
        full.setCapacity(1);
        inside = f.student("Inside");
        first = f.student("First");
        second = f.student("Second");
        f.enroll(inside, full, "ACTIVE");
        f.flushAndClear();
        DbFixture.loginAs(f.user("Admin", User.Role.ADMIN));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private String mail(Student s) {
        return s.getUser().getEmail();
    }

    private String status(Student s, CourseSection section) {
        return em.createQuery("select e.status from Enrollment e where e.student.id = :st and e.courseSection.id = :s",
                        String.class).setParameter("st", s.getId()).setParameter("s", section.getId())
                .getResultStream().findFirst().orElse(null);
    }

    private long audited(String action) {
        return em.createQuery("select count(a) from AuditEntry a where a.action = :a and a.courseSectionId = :s", Long.class)
                .setParameter("a", action).setParameter("s", full.getId()).getSingleResult();
    }

    @Test
    void firstComeFirstServedWhenAStudentDrops() {
        assertThat(waitlist.join(mail(first), full.getId())).isEqualTo(new WaitlistService.Place(full.getId(), 1, 1));
        assertThat(waitlist.join(mail(second), full.getId())).isEqualTo(new WaitlistService.Place(full.getId(), 2, 2));
        // The enroll page shows the queue and the student's place in it.
        assertThat(courses.openSections(mail(second), null, "FULL", false, 0, 20).items())
                .filteredOn(s -> s.courseSectionId().equals(full.getId())).singleElement()
                .satisfies(s -> {
                    assertThat(s.waitlistLength()).isEqualTo(2);
                    assertThat(s.myWaitlistPosition()).isEqualTo(2);
                });

        DbFixture.loginAs(inside.getUser());
        enrollments.drop(mail(inside), full.getId());
        f.flushAndClear();

        assertThat(status(first, full)).isEqualTo("ACTIVE");
        assertThat(status(second, full)).isNull();
        assertThat(waitlist.placesOf(first.getId())).isEmpty();
        assertThat(waitlist.placesOf(second.getId())).containsExactly(new WaitlistService.Place(full.getId(), 1, 1));
        assertThat(audited("ENROLLED_FROM_WAITLIST")).isEqualTo(1);
    }

    @Test
    void theStudentSeesTheirWaitlistsAndPlaces() {
        waitlist.join(mail(first), full.getId());
        waitlist.join(mail(second), full.getId());

        assertThat(waitlist.mine(mail(second))).singleElement().satisfies(w -> {
            assertThat(w.courseSectionId()).isEqualTo(full.getId());
            assertThat(w.sectionCode()).isEqualTo("A");
            assertThat(w.position()).isEqualTo(2);
            assertThat(w.waiting()).isEqualTo(2);
        });
        assertThat(waitlist.mine(mail(inside))).isEmpty();
    }

    @Test
    void theEnrollListNamesTheSectionOfTheCourseTheStudentIsAlreadyIn() {
        CourseSection sibling = f.section(em.find(CourseSection.class, full.getId()).getCourse(), "B");
        f.flushAndClear();
        var sections = courses.openSections(mail(inside), null, "FULL", false, 0, 20).items();
        assertThat(sections).filteredOn(s -> s.courseSectionId().equals(sibling.getId())).singleElement()
                .extracting(com.educationalproject.studentlms.dto.StudentViews.OpenSection::inOtherSection).isEqualTo("A");
        // Not for the section they are in, nor for a student in neither.
        assertThat(sections).filteredOn(s -> s.courseSectionId().equals(full.getId())).singleElement()
                .extracting(com.educationalproject.studentlms.dto.StudentViews.OpenSection::inOtherSection).isNull();
        assertThat(courses.openSections(mail(first), null, "FULL", false, 0, 20).items())
                .allSatisfy(s -> assertThat(s.inOtherSection()).isNull());
    }

    @Test
    void whoeverNoLongerFitsIsSkippedAndTakenOff() {
        waitlist.join(mail(first), full.getId());
        waitlist.join(mail(second), full.getId());
        // Since joining, First took a class at the same time as the full section's.
        Classroom room = f.room("W1");
        f.schedule(full, room, "MONDAY");
        CourseSection other = f.section(f.course("OTHER"), "A");
        f.schedule(other, f.room("W2"), "MONDAY");
        f.enroll(first, other, "ACTIVE");
        f.flushAndClear();

        academic.dropEnrollment(em.createQuery("select e.id from Enrollment e where e.student.id = :s and e.courseSection.id = :c",
                Integer.class).setParameter("s", inside.getId()).setParameter("c", full.getId()).getSingleResult());
        f.flushAndClear();

        assertThat(status(first, full)).isNull();
        assertThat(status(second, full)).isEqualTo("ACTIVE");
        assertThat(waitlist.queueOf(full.getId())).isEmpty();
    }

    @Test
    void aDeactivatedAccountIsSkippedAndTakenOff() {
        waitlist.join(mail(first), full.getId());
        waitlist.join(mail(second), full.getId());
        em.find(User.class, first.getUser().getId()).setIsActive(false);

        DbFixture.loginAs(inside.getUser());
        enrollments.drop(mail(inside), full.getId());
        f.flushAndClear();

        assertThat(status(first, full)).isNull();
        assertThat(status(second, full)).isEqualTo("ACTIVE");
        assertThat(waitlist.queueOf(full.getId())).isEmpty();
    }

    /** 100,000 characters of Azerbaijani or Russian are twice as many bytes, more than a TEXT column holds. */
    @Test
    void theLongestAnswerFitsTheDatabaseButNotFromSomeoneWhoLeft() {
        var work = new com.educationalproject.studentlms.dto.SubmitAssignmentRequest();
        work.setAssessmentId(f.assessment(full, "Essay", "10").getId());
        work.setTextAnswer("ə".repeat(100_000));
        f.enroll(first, full, "DROPPED");
        f.flushAndClear();

        Integer id = submissions.submit(mail(inside), work).getSubmissionId();
        f.flushAndClear();
        assertThat(em.find(com.educationalproject.studentlms.entity.Submission.class, id).getTextAnswer()).hasSize(100_000);
        assertThatThrownBy(() -> submissions.submit(mail(first), work))
                .isInstanceOf(SecurityException.class).hasMessage("You are not enrolled in this course section");
    }

    @Test
    void moreCapacityFillsFromTheQueue() {
        waitlist.join(mail(first), full.getId());
        waitlist.join(mail(second), full.getId());

        UpdateSectionRequest more = new UpdateSectionRequest();
        more.setSectionCode("A");
        more.setCapacity(3);
        more.setStatus("ACTIVE");
        more.setVersion(DbFixture.versionOf(em, CourseSection.class, full.getId()));
        academic.updateSection(full.getId(), more);
        f.flushAndClear();

        assertThat(status(first, full)).isEqualTo("ACTIVE");
        assertThat(status(second, full)).isEqualTo("ACTIVE");
        assertThat(audited("ENROLLED_FROM_WAITLIST")).isEqualTo(2);
    }

    @Test
    void lockedGradesFillNothing() {
        waitlist.join(mail(first), full.getId());
        em.find(CourseSection.class, full.getId()).setGradesSubmittedAt(LocalDateTime.now(clock));
        em.createQuery("update Enrollment e set e.status = 'DROPPED' where e.courseSection.id = :s")
                .setParameter("s", full.getId()).executeUpdate();
        f.flushAndClear();

        assertThat(waitlist.fillFreeSeats(full.getId())).isZero();
        assertThat(status(first, full)).isNull();
    }

    @Test
    void whoMayJoin() {
        assertThatThrownBy(() -> waitlist.join(mail(inside), full.getId()))
                .isInstanceOf(IllegalStateException.class).hasMessage("Already enrolled in this course section");
        waitlist.join(mail(first), full.getId());
        assertThatThrownBy(() -> waitlist.join(mail(first), full.getId()))
                .isInstanceOf(IllegalStateException.class).hasMessage("Already on the waitlist for this section");

        CourseSection roomy = f.section(f.course("ROOMY"), "A");
        f.flushAndClear();
        assertThatThrownBy(() -> waitlist.join(mail(second), roomy.getId()))
                .isInstanceOf(IllegalStateException.class).hasMessage("This section has free seats: enroll instead");

        Student gone = f.student("Gone");
        f.enroll(gone, full, "DROPPED");
        f.flushAndClear();
        assertThatThrownBy(() -> waitlist.join(mail(gone), full.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("You were enrolled in this section before; ask an admin to reinstate you");

        // Another section of the same course this term: not allowed, as for enrolling.
        CourseSection sibling = f.section(em.find(CourseSection.class, full.getId()).getCourse(), "B");
        f.enroll(second, sibling, "ACTIVE");
        f.flushAndClear();
        assertThatThrownBy(() -> waitlist.join(mail(second), full.getId()))
                .isInstanceOf(IllegalStateException.class).hasMessageStartingWith("Already enrolled in");

        waitlist.leave(mail(first), full.getId());
        assertThatThrownBy(() -> waitlist.leave(mail(first), full.getId()))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("You are not on the waitlist for this section");
    }

    @Test
    void anAdminSeesTheQueueAndCanTakeSomeoneOff() {
        waitlist.join(mail(first), full.getId());
        waitlist.join(mail(second), full.getId());

        assertThat(waitlist.queueOf(full.getId())).extracting(WaitlistService.Waiting::position, WaitlistService.Waiting::studentId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1L, first.getId()), org.assertj.core.groups.Tuple.tuple(2L, second.getId()));

        waitlist.remove(full.getId(), first.getId());
        assertThat(waitlist.queueOf(full.getId())).extracting(WaitlistService.Waiting::position, WaitlistService.Waiting::studentId)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1L, second.getId()));
        assertThat(audited("WAITLIST_REMOVED")).isEqualTo(1);
    }
}
