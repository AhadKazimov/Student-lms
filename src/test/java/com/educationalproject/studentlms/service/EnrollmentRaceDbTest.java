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
    Integer firstStudentId;
    String secondEmail;
    String tag;

    @AfterEach
    void cleanUp() {
        if (tag == null) {
            return;
        }
        tx.executeWithoutResult(s -> {
            em.createQuery("delete from Enrollment e where e.courseSection.id = :s").setParameter("s", sectionId).executeUpdate();
            em.createQuery("delete from CourseSection c where c.id = :s").setParameter("s", sectionId).executeUpdate();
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

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
