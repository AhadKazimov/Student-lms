package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.EnrollRequest;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.util.ServerMessages;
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

/** On leave, graduated, withdrawn: against the configured MySQL database, in a transaction rolled back. */
@SpringBootTest
@Transactional
class StudentStatusDbTest {

    @Autowired StudentStatusService statuses;
    @Autowired StudentEnrollmentService enrollments;
    @Autowired AdminAcademicService academic;
    @Autowired AdminCatalogService catalog;
    @Autowired WaitlistService waitlist;
    @Autowired CurrentUserService me;
    @Autowired EntityManager em;
    @Autowired Clock clock;

    DbFixture f;
    CourseSection section;
    Student ali;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        section = f.section(f.course("STAT"), "A");
        ali = f.student("Ali");
        f.flushAndClear();
        DbFixture.loginAs(f.user("Admin", User.Role.ADMIN));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    private void change(String status) {
        statuses.change(ali.getId(), status);
        f.flushAndClear();
    }

    private Student stored() {
        return em.find(Student.class, ali.getId());
    }

    @Test
    void onlyActiveStudentsCanEnrollWhoeverDoesIt() {
        EnrollRequest request = new EnrollRequest();
        request.setCourseSectionId(section.getId());
        for (String status : new String[]{"ON_LEAVE", "GRADUATED", "WITHDRAWN"}) {
            change(status);
            String message = "Only active students can enroll. Current status: " + status.toLowerCase().replace('_', ' ');
            assertThatThrownBy(() -> enrollments.enroll(ali.getUser().getEmail(), request))
                    .isInstanceOf(IllegalStateException.class).hasMessage(message);
            // Not a warning staff may pass over.
            assertThatThrownBy(() -> enrollments.enrollByStaff(ali.getId(), section.getId(), true)).hasMessage(message);
            assertThat(me.me(ali.getUser().getEmail()).studentStatus()).isEqualTo(status);
        }
        change("active");
        enrollments.enroll(ali.getUser().getEmail(), request);
    }

    @Test
    void aDroppedEnrollmentIsNotReinstatedAndAFullSectionHasNoQueueForThem() {
        Enrollment dropped = f.enroll(ali, section, "DROPPED");
        CourseSection full = f.section(f.course("FULLS"), "A");
        full.setCapacity(0);
        change("ON_LEAVE");
        assertThatThrownBy(() -> academic.reinstateEnrollment(dropped.getId(), true))
                .hasMessage("Only active students can enroll. Current status: on leave");
        assertThatThrownBy(() -> waitlist.join(ali.getUser().getEmail(), full.getId()))
                .hasMessage("Only active students can enroll. Current status: on leave");
    }

    @Test
    void unfinishedCoursesComeFirst() {
        f.enroll(ali, section, "ACTIVE");
        f.flushAndClear();
        assertThatThrownBy(() -> statuses.change(ali.getId(), "GRADUATED")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("is enrolled in 1 section whose grades are not submitted yet");

        em.find(CourseSection.class, section.getId()).setGradesSubmittedAt(LocalDateTime.now(clock));
        change("GRADUATED");
        assertThat(stored().getStatus()).isEqualTo("GRADUATED");
    }

    @Test
    void waitlistPlacesAreGivenUp() {
        section = em.find(CourseSection.class, section.getId());
        section.setCapacity(0);
        f.flushAndClear();
        waitlist.join(ali.getUser().getEmail(), section.getId());
        change("WITHDRAWN");
        assertThat(waitlist.placesOf(ali.getId())).isEmpty();
    }

    @Test
    void graduatingSetsTheYearAndIsRecorded() {
        long studying = catalog.dashboard(f.fall.getId()).activeStudents();
        em.find(Student.class, ali.getId()).setAdmissionYear(LocalDate.now(clock).getYear() - 1);
        assertThat(stored().yearOfStudy(LocalDate.now(clock))).isNotNull();

        change("GRADUATED");
        assertThat(stored().getGraduationYear()).isEqualTo(LocalDate.now(clock).getYear());
        assertThat(stored().yearOfStudy(LocalDate.now(clock))).isNull();
        assertThat(catalog.dashboard(f.fall.getId()).activeStudents()).isEqualTo(studying - 1);
        change("GRADUATED"); // no change, no second record
        assertThat(audited()).isEqualTo(1);

        change("ACTIVE");
        assertThat(stored().getGraduationYear()).isNull();
        assertThat(audited()).isEqualTo(2);
    }

    private long audited() {
        return em.createQuery("select count(a) from AuditEntry a where a.action = 'STUDENT_STATUS_CHANGED' and a.entityId = :id",
                Long.class).setParameter("id", ali.getId()).getSingleResult();
    }

    @Test
    void refusesUnknownStatusesAndStudents() {
        assertThatThrownBy(() -> statuses.change(ali.getId(), "asleep"))
                .hasMessage("status must be one of ACTIVE, ON_LEAVE, GRADUATED, WITHDRAWN");
        assertThatThrownBy(() -> statuses.change(ali.getId(), null)).hasMessage("status is required");
        assertThatThrownBy(() -> statuses.change(-1, "ACTIVE")).hasMessage("Student not found: -1");
        assertThat(ServerMessages.translate("Only active students can enroll. Current status: on leave", "az"))
                .isEqualTo("Yalnız aktiv tələbələr kurslara yazıla bilər. Hazırkı status: akademik məzuniyyətdə");
    }
}
