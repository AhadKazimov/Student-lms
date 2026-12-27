package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.EnrollRequest;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The race the load test found: a section with one place left, and two enrollments at the same moment. The
 * second one reads (taking MySQL's snapshot) before the first has committed, then waits for the section lock.
 * Once it has the lock it must count the first enrollment, which its snapshot does not contain, and refuse.
 * Runs real, committed transactions against MySQL and deletes its data afterwards.
 */
@SpringBootTest
class EnrollmentRaceDbTest {

    @Autowired StudentEnrollmentService enrollments;
    @Autowired CourseSectionRepository sections;
    @Autowired PlatformTransactionManager transactions;
    @Autowired EntityManager em;

    TransactionTemplate tx;
    Integer sectionId;
    Integer otherSectionId;
    Integer firstStudentId;
    String secondEmail;
    String tag;

    @AfterEach
    void cleanUp() {
        if (tag == null) {
            return;
        }
        tx.executeWithoutResult(s -> {
            for (Integer id : java.util.Arrays.asList(sectionId, otherSectionId)) {
                em.createQuery("delete from Enrollment e where e.courseSection.id = :s").setParameter("s", id).executeUpdate();
                em.createQuery("delete from CourseSection c where c.id = :s").setParameter("s", id).executeUpdate();
            }
            em.createQuery("delete from Course c where c.courseCode like :t").setParameter("t", "T" + tag + "%").executeUpdate();
            em.createQuery("delete from Student s where s.user.email like :t").setParameter("t", "%-" + tag + "@test.invalid").executeUpdate();
            em.createQuery("delete from User u where u.email like :t").setParameter("t", "%-" + tag + "@test.invalid").executeUpdate();
            em.createQuery("delete from Semester s where s.name = :n").setParameter("n", "Fall " + tag).executeUpdate();
            em.createQuery("delete from AcademicYear y where y.name = :n").setParameter("n", "T-" + tag).executeUpdate();
            em.createQuery("delete from Specialization s where s.name = :n").setParameter("n", "Spec " + tag).executeUpdate();
            em.createQuery("delete from Department d where d.code = :c").setParameter("c", "D" + tag).executeUpdate();
        });
    }

    @Test
    void anEnrollmentThatWaitedForTheLockStillSeesTheOneBeforeIt() throws Exception {
        tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(s -> {
            DbFixture f = new DbFixture(em);
            tag = f.tag;
            CourseSection section = f.section(f.course("R"), "A");
            section.setCapacity(1);
            Student first = f.student("First");
            Student second = f.student("Second");
            sectionId = section.getId();
            firstStudentId = first.getId();
            secondEmail = second.getUser().getEmail();
        });

        CountDownLatch locked = new CountDownLatch(1);
        // The first enrollment: takes the section lock, saves, and commits a moment later.
        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> tx.executeWithoutResult(s -> {
            CourseSection section = sections.findByIdForUpdate(sectionId).orElseThrow();
            Enrollment e = new Enrollment();
            e.setStudent(em.find(Student.class, firstStudentId));
            e.setCourseSection(section);
            e.setEnrollmentDate(LocalDate.now());
            e.setStatus("ACTIVE");
            em.persist(e);
            em.flush();
            locked.countDown();
            sleep(1500); // the second one reads and then waits for the lock meanwhile
        }));
        assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

        // The second: reads before the first commits, waits for the lock, and must then find the section full.
        EnrollRequest request = new EnrollRequest();
        request.setCourseSectionId(sectionId);
        assertThatThrownBy(() -> enrollments.enroll(secondEmail, request))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("This course section is full");
        first.get(10, TimeUnit.SECONDS);

        Long active = tx.execute(s -> em.createQuery(
                        "select count(e) from Enrollment e where e.courseSection.id = :s and e.status = 'ACTIVE'", Long.class)
                .setParameter("s", sectionId).getSingleResult());
        assertThat(active).isEqualTo(1);
    }

    /** One student, two sections, one credit limit: the second enrollment waits for the first and counts its credits. */
    @Test
    void twoEnrollmentsOfOneStudentKeepToTheCreditLimit() throws Exception {
        tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(s -> {
            DbFixture f = new DbFixture(em);
            tag = f.tag;
            f.fall.setCreditLimit(4); // one course
            sectionId = f.section(f.course("R"), "A").getId();
            otherSectionId = f.section(f.course("Q"), "A").getId();
            secondEmail = f.student("Second").getUser().getEmail();
        });

        CountDownLatch enrolled = new CountDownLatch(1);
        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> tx.executeWithoutResult(s -> {
            enrollments.enroll(secondEmail, request(sectionId));
            em.flush();
            enrolled.countDown();
            sleep(1500);
        }));
        assertThat(enrolled.await(10, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(() -> enrollments.enroll(secondEmail, request(otherSectionId)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("the limit is 4");
        first.get(10, TimeUnit.SECONDS);
    }

    private static EnrollRequest request(Integer sectionId) {
        EnrollRequest r = new EnrollRequest();
        r.setCourseSectionId(sectionId);
        return r;
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
