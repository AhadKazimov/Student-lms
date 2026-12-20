package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.dto.StudentViews.MyEnrollment;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Students drop a course themselves until 14 days after the semester starts (app.enrollment.drop-days), while its
 * grades are open; the audit log records it. Against the configured MySQL database, in a transaction rolled back.
 */
@SpringBootTest
@Transactional
class StudentDropDbTest {

    @Autowired StudentEnrollmentService enrollments;
    @Autowired StudentCourseService courses;
    @Autowired EntityManager em;
    @Autowired Clock clock;

    DbFixture f;
    Student ali;
    String email;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        ali = f.student("Ali");
        email = ali.getUser().getEmail();
        DbFixture.loginAs(ali.getUser());
    }

    /** A section of a semester that started `daysAgo` days ago, with Ali in it. */
    private CourseSection sectionStarted(int daysAgo) {
        Semester term = f.persist(new Semester(), s -> {
            s.setAcademicYear(f.year);
            s.setName("Term " + daysAgo + " " + f.fall.getName());
            s.setStartDate(LocalDate.now(clock).minusDays(daysAgo));
            s.setEndDate(LocalDate.now(clock).plusDays(100));
        });
        CourseSection s = f.section(f.course("C" + daysAgo), "A");
        s.setSemester(term);
        f.enroll(ali, s, "ACTIVE");
        f.flushAndClear();
        return s;
    }

    private String status(CourseSection s) {
        return em.createQuery("select e.status from Enrollment e where e.student.id = :st and e.courseSection.id = :s",
                        String.class)
                .setParameter("st", ali.getId()).setParameter("s", s.getId()).getSingleResult();
    }

    private MyEnrollment mine(CourseSection s) {
        return courses.myEnrollments(email).stream().filter(e -> e.courseSectionId().equals(s.getId())).findFirst()
                .orElseThrow();
    }

    @Test
    void dropsUntilTheLastDayAndRecordsIt() {
        CourseSection lastDay = sectionStarted(14);
        assertThat(mine(lastDay).canDrop()).isTrue();
        assertThat(mine(lastDay).dropUntil()).isEqualTo(LocalDate.now(clock));

        enrollments.drop(email, lastDay.getId());

        assertThat(status(lastDay)).isEqualTo("DROPPED");
        assertThat(mine(lastDay).canDrop()).isFalse();
        Long logged = em.createQuery("select count(a) from AuditEntry a where a.action = 'ENROLLMENT_DROPPED'"
                        + " and a.entityId = :id and a.actorEmail = :me", Long.class)
                .setParameter("id", em.createQuery("select e.id from Enrollment e where e.courseSection.id = :s",
                        Integer.class).setParameter("s", lastDay.getId()).getSingleResult())
                .setParameter("me", email).getSingleResult();
        assertThat(logged).isEqualTo(1);
    }

    @Test
    void afterTheDeadlineOnlyAnAdminCanDrop() {
        CourseSection late = sectionStarted(15);
        assertThat(mine(late).canDrop()).isFalse();

        assertThatThrownBy(() -> enrollments.drop(email, late.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The last day to drop this course was " + LocalDate.now(clock).minusDays(1)
                        + ". Ask an admin to take you out of it.");
        assertThat(status(late)).isEqualTo("ACTIVE");
    }

    @Test
    void theSemesterOwnLastDayWins() {
        // Started 30 days ago, but the admin set today as the last day: still allowed.
        CourseSection extended = sectionStarted(30);
        em.find(Semester.class, extended.getSemester().getId()).setDropDeadline(LocalDate.now(clock));
        // Started yesterday, but the admin set yesterday as the last day: already over.
        CourseSection shortened = sectionStarted(1);
        em.find(Semester.class, shortened.getSemester().getId()).setDropDeadline(LocalDate.now(clock).minusDays(1));
        f.flushAndClear();

        assertThat(mine(extended).canDrop()).isTrue();
        assertThat(mine(shortened).canDrop()).isFalse();
        assertThatThrownBy(() -> enrollments.drop(email, shortened.getId())).isInstanceOf(IllegalStateException.class);
        enrollments.drop(email, extended.getId());
        assertThat(status(extended)).isEqualTo("DROPPED");
    }

    @Test
    void notOnceGradesAreSubmitted() {
        CourseSection graded = sectionStarted(1);
        em.find(CourseSection.class, graded.getId()).setGradesSubmittedAt(LocalDateTime.now(clock));
        f.flushAndClear();

        assertThat(mine(graded).canDrop()).isFalse();
        assertThatThrownBy(() -> enrollments.drop(email, graded.getId())).isInstanceOf(IllegalStateException.class);
        assertThat(status(graded)).isEqualTo("ACTIVE");
    }

    @Test
    void onlyTheirOwnActiveEnrollment() {
        CourseSection s = sectionStarted(1);
        enrollments.drop(email, s.getId());
        assertThatThrownBy(() -> enrollments.drop(email, s.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Only an ACTIVE enrollment can be dropped; this one is DROPPED");

        CourseSection other = f.section(f.course("X"), "A");
        f.flushAndClear();
        assertThatThrownBy(() -> enrollments.drop(email, other.getId()))
                .isInstanceOf(SecurityException.class)
                .hasMessage("You are not enrolled in this course section");
    }
}
