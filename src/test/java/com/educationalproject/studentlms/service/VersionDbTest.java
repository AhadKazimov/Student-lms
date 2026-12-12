package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.BuildingRequest;
import com.educationalproject.studentlms.dto.CourseRequest;
import com.educationalproject.studentlms.dto.GradeSubmissionRequest;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.Building;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.repository.BuildingRepository;
import com.educationalproject.studentlms.util.StaleVersionException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Two people editing the same record: the second save, based on the version both of them read, is refused
 * instead of silently overwriting the first. Runs against the real MySQL database.
 */
@SpringBootTest
class VersionDbTest {

    @Nested
    @Transactional
    class OneAfterTheOther {

        @Autowired AdminAcademicService admin;
        @Autowired AdminTermService terms;
        @Autowired AssessmentService assessments;
        @Autowired MaterialService materials;
        @Autowired SubmissionService submissions;
        @Autowired EntityManager em;

        @AfterEach
        void logout() {
            SecurityContextHolder.clearContext();
        }

        @Test
        void theSecondEditFromTheSameVersionIsRefusedAndTheFirstIsKept() {
            DbFixture f = new DbFixture(em);
            Course course = f.course("V");
            int read = DbFixture.versionOf(em, Course.class, course.getId());

            admin.updateCourse(course.getId(), courseRequest(course, "First change", read));
            assertThat(DbFixture.versionOf(em, Course.class, course.getId())).isEqualTo(read + 1);

            assertThatThrownBy(() -> admin.updateCourse(course.getId(), courseRequest(course, "Second change", read)))
                    .isInstanceOf(StaleVersionException.class)
                    .hasMessage("Someone else changed this since you opened it. Reload to see their change.");
            f.flushAndClear();
            assertThat(em.find(Course.class, course.getId()).getCourseName()).isEqualTo("First change");

            // After reloading, the same edit goes through.
            int reloaded = DbFixture.versionOf(em, Course.class, course.getId());
            admin.updateCourse(course.getId(), courseRequest(course, "Second change", reloaded));
            f.flushAndClear();
            assertThat(em.find(Course.class, course.getId()).getCourseName()).isEqualTo("Second change");
        }

        @Test
        void anEditMustSayWhichVersionItStartedFrom() {
            DbFixture f = new DbFixture(em);
            Course course = f.course("V");
            assertThatThrownBy(() -> admin.updateCourse(course.getId(), courseRequest(course, "No version", null)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("version is required: send the version you read with the record");
        }

        @Test
        void twoTeachersGradingTheSameWorkCannotOverwriteEachOther() {
            DbFixture f = new DbFixture(em);
            CourseSection section = f.section(f.course("V"), "A");
            Teacher nigar = f.teacher("Huseynova");
            Teacher kamran = f.teacher("Mammadov");
            f.assign(nigar, section);
            f.assign(kamran, section);
            var ali = f.student("Aliyev");
            f.enroll(ali, section, "ACTIVE");
            Assessment hw = f.assessment(section, "HW", "100");
            Submission work = f.persist(new Submission(), s -> {
                s.setStudent(ali);
                s.setAssessment(hw);
                s.setTextAnswer("answer");
                s.setSubmittedAt(LocalDateTime.of(2026, 9, 19, 10, 0));
                s.setStatus("SUBMITTED");
            });
            // Both open the work at the same version.
            int bothRead = DbFixture.versionOf(em, Submission.class, work.getId());

            DbFixture.loginAs(nigar.getUser());
            var saved1 = submissions.grade(nigar.getUser().getEmail(), grade(work, "8", "Good", bothRead));
            // The reply carries the new version, so the same screen can change the grade again.
            assertThat(saved1.getVersion()).isEqualTo(bothRead + 1);
            long auditBefore = auditRows();

            DbFixture.loginAs(kamran.getUser());
            assertThatThrownBy(() -> submissions.grade(kamran.getUser().getEmail(), grade(work, "3", "Weak", bothRead)))
                    .isInstanceOf(StaleVersionException.class);

            f.flushAndClear();
            Submission saved = em.find(Submission.class, work.getId());
            assertThat(saved.getScore()).isEqualByComparingTo("8");
            assertThat(saved.getFeedback()).isEqualTo("Good");
            assertThat(auditRows()).as("a refused grade is not logged").isEqualTo(auditBefore);
        }

        /** The version is checked before anything else, so an otherwise empty edit shows the check alone. */
        @Test
        void everyKindOfEditableRecordRefusesAnOlderVersion() {
            DbFixture f = new DbFixture(em);
            Course course = f.course("V");
            CourseSection section = f.section(course, "A");
            var room = f.room("V1");
            var schedule = f.schedule(section, room, "MONDAY");
            Teacher nigar = f.teacher("Huseynova");
            f.assign(nigar, section);
            Assessment hw = f.assessment(section, "HW", "100");
            var material = f.persist(new com.educationalproject.studentlms.entity.Material(), m -> {
                m.setCourseSection(section);
                m.setTeacher(nigar);
                m.setTitle("Slides");
            });
            String teacher = nigar.getUser().getEmail();
            int older = -1;

            java.util.Map<String, org.assertj.core.api.ThrowableAssert.ThrowingCallable> edits = new java.util.LinkedHashMap<>();
            edits.put("course", () -> admin.updateCourse(course.getId(), withVersion(new CourseRequest(), older)));
            edits.put("section", () -> admin.updateSection(section.getId(),
                    withVersion(new com.educationalproject.studentlms.dto.UpdateSectionRequest(), older)));
            edits.put("building", () -> admin.updateBuilding(room.getBuilding().getId(), withVersion(new BuildingRequest(), older)));
            edits.put("room", () -> admin.updateClassroom(room.getId(),
                    withVersion(new com.educationalproject.studentlms.dto.ClassroomRequest(), older)));
            edits.put("class time", () -> admin.updateClassSchedule(schedule.getId(),
                    withVersion(new com.educationalproject.studentlms.dto.ClassScheduleRequest(), older)));
            edits.put("academic year", () -> terms.updateAcademicYear(f.year.getId(),
                    withVersion(new com.educationalproject.studentlms.dto.AcademicYearRequest(), older)));
            edits.put("semester", () -> terms.updateSemester(f.fall.getId(),
                    withVersion(new com.educationalproject.studentlms.dto.SemesterRequest(), older)));
            edits.put("assessment", () -> assessments.updateAssessment(teacher, hw.getId(),
                    withVersion(new com.educationalproject.studentlms.dto.UpdateAssessmentRequest(), older)));
            edits.put("material", () -> materials.updateMaterial(teacher, material.getId(),
                    withVersion(new com.educationalproject.studentlms.dto.UpdateMaterialRequest(), older)));
            DbFixture.loginAs(nigar.getUser());

            edits.forEach((kind, edit) -> assertThatThrownBy(edit).as(kind).isInstanceOf(StaleVersionException.class));
        }

        private long auditRows() {
            em.flush();
            return em.createQuery("select count(a) from AuditEntry a", Long.class).getSingleResult();
        }
    }

    /**
     * Two saves at the very same moment both pass the version check, because neither has committed yet. The one
     * that commits second is still refused, by JPA's own check when it writes.
     */
    @Nested
    class AtTheSameMoment {

        @Autowired AdminAcademicService admin;
        @Autowired BuildingRepository buildings;
        @Autowired PlatformTransactionManager transactions;

        @Test
        void theSecondCommitIsRefusedByTheDatabaseWrite() {
            String tag = UUID.randomUUID().toString().substring(0, 8);
            TransactionTemplate tx = new TransactionTemplate(transactions);
            TransactionTemplate separate = new TransactionTemplate(transactions);
            separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            Integer id = tx.execute(s -> {
                Building b = new Building();
                b.setName("Race " + tag);
                return buildings.save(b).getId();
            });
            try {
                assertThatThrownBy(() -> tx.executeWithoutResult(first -> {
                    // The first save has checked the version and changed the name, but has not committed yet...
                    admin.updateBuilding(id, buildingRequest("First " + tag, 0));
                    // ...when a second save, from the same version, checks and commits.
                    separate.executeWithoutResult(second -> admin.updateBuilding(id, buildingRequest("Second " + tag, 0)));
                })).isInstanceOf(OptimisticLockingFailureException.class);

                Building saved = buildings.findById(id).orElseThrow();
                assertThat(saved.getName()).isEqualTo("Second " + tag);
                assertThat(saved.getVersion()).isEqualTo(1);
            } finally {
                tx.executeWithoutResult(s -> buildings.deleteById(id));
            }
        }
    }

    private static CourseRequest courseRequest(Course course, String name, Integer version) {
        CourseRequest r = new CourseRequest();
        r.setDepartmentId(course.getDepartment().getId());
        r.setCourseCode(course.getCourseCode());
        r.setCourseName(name);
        r.setCredits(6);
        r.setVersion(version);
        return r;
    }

    private static GradeSubmissionRequest grade(Submission s, String score, String feedback, int version) {
        GradeSubmissionRequest r = new GradeSubmissionRequest();
        r.setSubmissionId(s.getId());
        r.setScore(new BigDecimal(score));
        r.setFeedback(feedback);
        r.setVersion(version);
        return r;
    }

    private static BuildingRequest buildingRequest(String name, int version) {
        BuildingRequest r = new BuildingRequest();
        r.setName(name);
        r.setVersion(version);
        return r;
    }

    /** Sets `version` on any edit request (they all have one). */
    private static <T> T withVersion(T request, int version) {
        try {
            request.getClass().getMethod("setVersion", Integer.class).invoke(request, version);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return request;
    }
}
