package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AssignTeacherRequest;
import com.educationalproject.studentlms.dto.ChangePasswordRequest;
import com.educationalproject.studentlms.dto.CreateAssessmentRequest;
import com.educationalproject.studentlms.dto.RegisterStudentRequest;
import com.educationalproject.studentlms.dto.RegisterTeacherRequest;
import com.educationalproject.studentlms.dto.ReviewExamRequest;
import com.educationalproject.studentlms.dto.UpdateAssessmentRequest;
import com.educationalproject.studentlms.dto.UpdateSectionRequest;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.AuditEntry;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.Classroom;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.ExamSubmission;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AuditEntryRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every logged action writes exactly one audit row, with the right record and actor. (Grading, attendance,
 * final grades, enrollments and grade submission are covered the same way in AuditDbTest and
 * GradeSubmissionDbTest.) Runs against the configured MySQL in a transaction that is rolled back.
 */
@SpringBootTest
@Transactional
class AuditCoverageDbTest {

    @Autowired AssessmentService assessments;
    @Autowired AccountService accounts;
    @Autowired StudentService students;
    @Autowired TeacherService teachers;
    @Autowired AdminAcademicService admin;
    @Autowired AdminTermService terms;
    @Autowired ExamSubmissionService exams;
    @Autowired AuditEntryRepository auditRows;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired EntityManager em;

    DbFixture f;
    User adminUser;
    Teacher nigar;
    CourseSection a;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        adminUser = f.user("Admin", User.Role.ADMIN);
        nigar = f.teacher("Huseynova");
        a = f.section(f.course("CS"), "A");
        f.assign(nigar, a);
        DbFixture.loginAs(adminUser);
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    /** Runs the change and returns the single audit row it wrote; fails if it wrote none or several. */
    private AuditEntry exactlyOne(String action, Runnable change) {
        long before = auditRows.count();
        change.run();
        em.flush();
        assertThat(auditRows.count()).as("audit rows written by " + action).isEqualTo(before + 1);
        AuditEntry e = auditRows.findAll(Sort.by(Sort.Direction.DESC, "id")).get(0);
        assertThat(e.getAction()).isEqualTo(action);
        return e;
    }

    @Test
    void assessmentsCreatedChangedAndDeleted() {
        DbFixture.loginAs(nigar.getUser());
        String teacher = nigar.getUser().getEmail();
        CreateAssessmentRequest create = new CreateAssessmentRequest();
        create.setCourseSectionId(a.getId());
        create.setTitle("Quiz");
        create.setType("QUIZ");
        create.setMaxPoints(new BigDecimal("10"));
        create.setWeight(new BigDecimal("20"));

        AuditEntry created = exactlyOne("ASSESSMENT_CREATED", () -> assessments.createAssessment(teacher, create));
        assertThat(created.getCourseSectionId()).isEqualTo(a.getId());
        assertThat(created.getActorUserId()).isEqualTo(nigar.getUser().getId());

        UpdateAssessmentRequest update = new UpdateAssessmentRequest();
        update.setTitle("Quiz 1");
        update.setType("QUIZ");
        update.setMaxPoints(new BigDecimal("10"));
        update.setWeight(new BigDecimal("25"));
        Integer id = created.getEntityId();
        update.setVersion(DbFixture.versionOf(em, Assessment.class, id));
        AuditEntry changed = exactlyOne("ASSESSMENT_CHANGED", () -> assessments.updateAssessment(teacher, id, update));
        assertThat(changed.getDetails()).contains("\"weight\":20").contains("\"weight\":25");

        exactlyOne("ASSESSMENT_DELETED", () -> assessments.deleteAssessment(teacher, id));
    }

    @Test
    void accountsCreatedDeactivatedActivatedAndCodesIssued() {
        RegisterStudentRequest s = new RegisterStudentRequest();
        s.setFirstName("New");
        s.setLastName("Student");
        s.setEmail(f.email("newstudent"));
        s.setUniversityNumber("U-" + f.tag);
        s.setSpecializationId(f.spec.getId());
        s.setAdmissionYear(2026);
        AuditEntry createdStudent = exactlyOne("ACCOUNT_CREATED", () -> students.registerStudent(s));
        assertThat(createdStudent.getDetails()).contains("STUDENT").doesNotContain("code");

        RegisterTeacherRequest t = new RegisterTeacherRequest();
        t.setFirstName("New");
        t.setLastName("Teacher");
        t.setEmail(f.email("newteacher"));
        t.setDepartmentId(f.dept.getId());
        exactlyOne("ACCOUNT_CREATED", () -> teachers.registerTeacher(t));

        Integer userId = createdStudent.getSubjectUserId();
        exactlyOne("ACCOUNT_DEACTIVATED", () -> accounts.setActive(adminUser.getEmail(), userId, false));
        exactlyOne("ACCOUNT_ACTIVATED", () -> accounts.setActive(adminUser.getEmail(), userId, true));
        // Activating an active account changes nothing and logs nothing.
        long rows = auditRows.count();
        accounts.setActive(adminUser.getEmail(), userId, true);
        assertThat(auditRows.count()).isEqualTo(rows);

        var code = accounts.issueCode(userId);
        // issueCode above wrote one row; check it is the code issue and does not hold the code.
        AuditEntry issued = auditRows.findAll(Sort.by(Sort.Direction.DESC, "id")).get(0);
        assertThat(issued.getAction()).isEqualTo("RESET_CODE_ISSUED");
        assertThat(String.valueOf(issued.getDetails())).doesNotContain(code.code());
    }

    @Test
    void passwordChangedNeverLogsThePassword() {
        User ali = f.user("Aliyev", User.Role.STUDENT);
        ali.setPasswordHash(passwordEncoder.encode("old-secret-1"));
        DbFixture.loginAs(ali);
        ChangePasswordRequest r = new ChangePasswordRequest();
        r.setCurrentPassword("old-secret-1");
        r.setNewPassword("new-secret-22");

        AuditEntry e = exactlyOne("PASSWORD_CHANGED", () -> accounts.changeOwnPassword(ali.getEmail(), r));

        assertThat(e.getSubjectUserId()).isEqualTo(ali.getId());
        assertThat(String.valueOf(e.getDetails())).doesNotContain("secret");
    }

    @Test
    void teachersAssignedAndUnassignedAndSectionsChanged() {
        Teacher other = f.teacher("Other");
        AssignTeacherRequest assign = new AssignTeacherRequest();
        assign.setTeacherId(other.getId());
        assign.setCourseSectionId(a.getId());
        AuditEntry assigned = exactlyOne("TEACHER_ASSIGNED", () -> admin.assignTeacher(assign));
        assertThat(assigned.getSubjectUserId()).isEqualTo(other.getUser().getId());
        exactlyOne("TEACHER_UNASSIGNED", () -> admin.unassignTeacher(a.getId(), other.getId()));

        UpdateSectionRequest u = new UpdateSectionRequest();
        u.setSectionCode("A");
        u.setCapacity(40);
        u.setStatus("ACTIVE");
        u.setVersion(DbFixture.versionOf(em, com.educationalproject.studentlms.entity.CourseSection.class, a.getId()));
        exactlyOne("SECTION_CHANGED", () -> admin.updateSection(a.getId(), u));
    }

    @Test
    void deletesAreLogged() {
        Classroom room = f.room("901");
        CourseSection empty = f.section(f.course("EM"), "E");
        ClassSchedule slot = f.schedule(empty, room, "TUESDAY");
        Course unused = f.course("UN");
        Semester spare = f.persist(new Semester(), s -> {
            s.setAcademicYear(f.year);
            s.setName("Spare " + f.tag);
            s.setStartDate(LocalDate.of(2027, 2, 1));
            s.setEndDate(LocalDate.of(2027, 5, 1));
        });
        f.flushAndClear();

        AuditEntry time = exactlyOne("CLASS_TIME_DELETED", () -> admin.deleteClassSchedule(slot.getId()));
        assertThat(time.getCourseSectionId()).isEqualTo(empty.getId());
        exactlyOne("SECTION_DELETED", () -> admin.deleteSection(empty.getId()));
        exactlyOne("COURSE_DELETED", () -> admin.deleteCourse(unused.getId()));
        exactlyOne("ROOM_DELETED", () -> admin.deleteClassroom(room.getId()));
        exactlyOne("BUILDING_DELETED", () -> admin.deleteBuilding(room.getBuilding().getId()));
        exactlyOne("SEMESTER_DELETED", () -> terms.deleteSemester(spare.getId()));
    }

    @Test
    void examPaperReviewsAreLoggedWithTheReason() {
        ExamSubmission one = paper();
        ExamSubmission two = paper();
        ReviewExamRequest approve = new ReviewExamRequest();
        approve.setDecision("APPROVED");
        ReviewExamRequest reject = new ReviewExamRequest();
        reject.setDecision("REJECTED");
        reject.setComment("Fix question 3");

        exactlyOne("EXAM_APPROVED", () -> exams.review(one.getId(), approve));
        AuditEntry rejected = exactlyOne("EXAM_REJECTED", () -> exams.review(two.getId(), reject));
        assertThat(rejected.getReason()).isEqualTo("Fix question 3");
        assertThat(rejected.getSubjectUserId()).isEqualTo(nigar.getUser().getId());
    }

    @Test
    void aRefusedChangeLogsNothing() {
        Assessment hw = f.assessment(a, "HW", "100");
        f.flushAndClear();
        DbFixture.loginAs(nigar.getUser());
        UpdateAssessmentRequest tooHeavy = new UpdateAssessmentRequest();
        tooHeavy.setTitle("HW");
        tooHeavy.setType("HOMEWORK");
        tooHeavy.setMaxPoints(new BigDecimal("10"));
        tooHeavy.setWeight(new BigDecimal("101"));
        tooHeavy.setVersion(DbFixture.versionOf(em, Assessment.class, hw.getId()));
        long rows = auditRows.count();

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> assessments.updateAssessment(nigar.getUser().getEmail(), hw.getId(), tooHeavy));

        assertThat(auditRows.count()).isEqualTo(rows);
    }

    private ExamSubmission paper() {
        return f.persist(new ExamSubmission(), x -> {
            x.setCourseSection(a);
            x.setTeacher(nigar);
            x.setExamType("MIDTERM");
            x.setFileUrl("https://files.test.invalid/m.pdf");
            x.setSubmittedAt(LocalDateTime.of(2026, 12, 1, 10, 0));
            x.setStatus(ExamSubmission.ExamStatus.PENDING);
        });
    }
}
