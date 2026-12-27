package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AttendanceRequest;
import com.educationalproject.studentlms.dto.AuditViews.AuditView;
import com.educationalproject.studentlms.dto.CreateAssessmentRequest;
import com.educationalproject.studentlms.dto.GradeSubmissionRequest;
import com.educationalproject.studentlms.dto.GradeSubmissionViews.GradesSubmitted;
import com.educationalproject.studentlms.dto.SubmitAssignmentRequest;
import com.educationalproject.studentlms.entity.AcademicYear;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.Building;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.Classroom;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.entity.User;
import jakarta.persistence.EntityManager;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Submitting final grades, the lock that follows, and reopening, against the configured MySQL database.
 * Every test runs in a transaction that is rolled back, so nothing is saved.
 */
@SpringBootTest
@Transactional
class GradeSubmissionDbTest {

    @Autowired GradeSubmissionService gradeSubmissions;
    @Autowired SubmissionService submissions;
    @Autowired AttendanceService attendance;
    @Autowired AssessmentService assessments;
    @Autowired GradeCalculationService grades;
    @Autowired AdminAcademicService admin;
    @Autowired TranscriptService transcripts;
    @Autowired TeacherWorkspaceService workspace;
    @Autowired AuditQueryService auditLog;
    @Autowired EntityManager em;

    private String tag;
    private Department dept;
    private Semester fall;
    private Classroom room;
    private Teacher nigar;
    private String teacherEmail;
    private CourseSection a;
    private Student ali;
    private Enrollment aliInA;
    private Assessment hw;
    private Submission aliHw;

    @BeforeEach
    void fixtures() {
        tag = UUID.randomUUID().toString().substring(0, 8);
        AcademicYear year = persist(new AcademicYear(), y -> y.setName("T-" + tag));
        fall = persist(new Semester(), s -> {
            s.setAcademicYear(year);
            s.setName("Fall " + tag);
            s.setStartDate(LocalDate.of(2026, 9, 1));
            s.setEndDate(LocalDate.of(2027, 1, 15));
        });
        dept = persist(new Department(), d -> { d.setName("Dept " + tag); d.setCode("D" + tag); });
        Building b = persist(new Building(), x -> x.setName("Bldg " + tag));
        room = persist(new Classroom(), c -> { c.setBuilding(b); c.setRoomNumber("101"); });
        nigar = teacher("Huseynova");
        teacherEmail = nigar.getUser().getEmail();
        a = section(course("CS"), "A");
        assign(nigar, a);
        ali = student("Aliyev");
        aliInA = enroll(ali, a, "ACTIVE");
        hw = assessment(a, "HW1", "100");
        aliHw = submit(ali, hw);
        loginAs(nigar.getUser());
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void submittingIsRefusedWhileHandedInWorkIsUngraded() {
        assertThatThrownBy(() -> gradeSubmissions.submit(teacherEmail, a.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("1 piece of handed-in work is not graded yet: HW1 (Test Aliyev)");
        assertThat(a.getGradesSubmittedAt()).isNull();
    }

    @Test
    void submittingIsRefusedUnlessTheWeightsAddUpTo100() {
        gradeAli("9");
        hw.setWeight(new BigDecimal("60"));
        flushAndClear();

        assertThatThrownBy(() -> gradeSubmissions.submit(teacherEmail, a.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The assessment weights add up to 60%; they must add up to 100% before final grades can be submitted");
    }

    @Test
    void onlyATeacherOfTheSectionCanSubmit() {
        Teacher other = teacher("Other");
        assertThatThrownBy(() -> gradeSubmissions.submit(other.getUser().getEmail(), a.getId()))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void submittingCalculatesLocksSavesTheGpaAndIsRecorded() {
        gradeAli("9");

        GradesSubmitted result = gradeSubmissions.submit(teacherEmail, a.getId());

        assertThat(result.submittedAt()).isNotNull();
        assertThat(result.grades()).singleElement().satisfies(g -> {
            assertThat(g.finalGrade()).isEqualByComparingTo("90");
            assertThat(g.letterGrade()).isEqualTo("A");
        });
        flushAndClear();
        CourseSection saved = em.find(CourseSection.class, a.getId());
        assertThat(saved.getGradesSubmittedAt()).isEqualTo(result.submittedAt());
        assertThat(saved.getGradesSubmittedBy()).isEqualTo(nigar.getUser().getId());
        assertThat(em.find(Student.class, ali.getId()).getCurrentGpa()).isEqualByComparingTo("4.00");
        assertThat(transcripts.getTranscriptById(ali.getId()).getCourses()).hasSize(1);
        assertThat(auditLog.search(a.getId(), null, "GRADES_SUBMITTED", null, null, null, null).items())
                .singleElement().satisfies(e -> assertThat(e.actorUserId()).isEqualTo(nigar.getUser().getId()));

        assertThatThrownBy(() -> gradeSubmissions.submit(teacherEmail, a.getId()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("locked until an admin reopens it");
    }

    @Test
    void theTranscriptLeavesOutSectionsNotSubmittedYet() {
        gradeAli("2.61");
        grades.teacherCalculateAll(teacherEmail, a.getId());
        flushAndClear();

        assertThat(transcripts.getTranscriptById(ali.getId()).getCourses()).isEmpty();
        assertThat(em.find(Student.class, ali.getId()).getCurrentGpa()).isNull();
    }

    @Test
    void aLockedSectionRefusesEveryChangeButStillReads() {
        gradeAli("9");
        ClassSchedule mon = schedule(a, "MONDAY");
        Student bob = student("Babayev");
        Enrollment bobInA = enroll(bob, a, "DROPPED");
        gradeSubmissions.submit(teacherEmail, a.getId());
        flushAndClear();

        assertLocked(() -> gradeAli("10"));
        assertLocked(() -> attendance.markAttendance(teacherEmail, mark(mon, "2026-09-07", "PRESENT")));
        assertLocked(() -> assessments.createAssessment(teacherEmail, newAssessment()));
        assertLocked(() -> assessments.deleteAssessment(teacherEmail, hw.getId()));
        assertLocked(() -> grades.teacherCalculateAll(teacherEmail, a.getId()));
        assertLocked(() -> admin.dropEnrollment(aliInA.getId()));
        assertLocked(() -> admin.reinstateEnrollment(bobInA.getId(), false));
        loginAs(bob.getUser());
        assertLocked(() -> submissions.submit(bob.getUser().getEmail(), handIn(assessment(a, "Late one", "0.01"))));

        assertThat(workspace.students(teacherEmail, a.getId())).hasSize(2);
        assertThat(workspace.assessments(teacherEmail, a.getId()).assessments()).isNotEmpty();
    }

    @Test
    void reopeningNeedsAReasonUnlocksRecalculatesTheGpaAndIsRecorded() {
        gradeAli("9");
        gradeSubmissions.submit(teacherEmail, a.getId());
        User adminUser = user("Admin", User.Role.ADMIN);
        loginAs(adminUser);

        assertThatThrownBy(() -> gradeSubmissions.reopen(a.getId(), "  "))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("reason is required");

        gradeSubmissions.reopen(a.getId(), "Wrong score for Ali on HW1");
        flushAndClear();

        assertThat(em.find(CourseSection.class, a.getId()).getGradesSubmittedAt()).isNull();
        assertThat(em.find(Student.class, ali.getId()).getCurrentGpa()).isEqualByComparingTo("0");
        AuditView e = auditLog.search(a.getId(), null, "GRADES_REOPENED", null, null, null, null).items().get(0);
        assertThat(e.reason()).isEqualTo("Wrong score for Ali on HW1");
        assertThat(e.actorRole()).isEqualTo("ADMIN");

        loginAs(nigar.getUser());
        gradeAli("10");
        assertThat(gradeSubmissions.submit(teacherEmail, a.getId()).grades().get(0).finalGrade()).isEqualByComparingTo("100");
    }

    @Test
    void onlyASubmittedSectionCanBeReopened() {
        assertThatThrownBy(() -> gradeSubmissions.reopen(a.getId(), "why"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Final grades for this section have not been submitted");
    }

    // ---------- helpers ----------

    private static void assertLocked(ThrowingCallable change) {
        assertThatThrownBy(change).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("locked until an admin reopens it");
    }

    private void gradeAli(String score) {
        GradeSubmissionRequest r = new GradeSubmissionRequest();
        r.setSubmissionId(aliHw.getId());
        r.setScore(new BigDecimal(score));
        r.setVersion(DbFixture.versionOf(em, Submission.class, aliHw.getId()));
        submissions.grade(teacherEmail, r);
    }

    private AttendanceRequest mark(ClassSchedule s, String date, String status) {
        AttendanceRequest r = new AttendanceRequest();
        r.setScheduleId(s.getId());
        r.setStudentId(ali.getId());
        r.setDate(date);
        r.setStatus(status);
        return r;
    }

    private CreateAssessmentRequest newAssessment() {
        CreateAssessmentRequest r = new CreateAssessmentRequest();
        r.setCourseSectionId(a.getId());
        r.setTitle("Quiz");
        r.setType("QUIZ");
        r.setMaxPoints(new BigDecimal("10"));
        r.setWeight(new BigDecimal("1"));
        return r;
    }

    private static SubmitAssignmentRequest handIn(Assessment x) {
        SubmitAssignmentRequest r = new SubmitAssignmentRequest();
        r.setAssessmentId(x.getId());
        r.setTextAnswer("late answer");
        return r;
    }

    private void loginAs(User u) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                u.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))));
    }

    private GradeSubmissionRequest gradeRequest(Submission s, String score, String feedback) {
        GradeSubmissionRequest r = new GradeSubmissionRequest();
        r.setSubmissionId(s.getId());
        r.setScore(new BigDecimal(score));
        r.setFeedback(feedback);
        r.setVersion(DbFixture.versionOf(em, Submission.class, s.getId()));
        return r;
    }

    private <T> T persist(T entity, Consumer<T> setup) {
        setup.accept(entity);
        em.persist(entity);
        return entity;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private Course course(String code) {
        return persist(new Course(), c -> {
            c.setDepartment(dept);
            c.setCourseCode("T" + tag + code);
            c.setCourseName("Course " + code);
            c.setCredits(4);
        });
    }

    private CourseSection section(Course course, String code) {
        return persist(new CourseSection(), s -> {
            s.setCourse(course);
            s.setSemester(fall);
            s.setSectionCode(code);
            s.setCapacity(30);
            s.setStatus("ACTIVE");
        });
    }

    private ClassSchedule schedule(CourseSection s, String day) {
        return persist(new ClassSchedule(), c -> {
            c.setCourseSection(s);
            c.setClassroom(room);
            c.setDayOfWeek(day);
            c.setStartTime(LocalTime.of(9, 0));
            c.setEndTime(LocalTime.of(10, 30));
        });
    }

    private User user(String name, User.Role role) {
        return persist(new User(), u -> {
            u.setFirstName("Test");
            u.setLastName(name);
            u.setEmail(name.toLowerCase() + "-" + tag + "@test.invalid");
            u.setPasswordHash("x");
            u.setRole(role);
        });
    }

    private Teacher teacher(String name) {
        User u = user(name, User.Role.TEACHER);
        return persist(new Teacher(), t -> { t.setUser(u); t.setDepartment(dept); });
    }

    private Student student(String name) {
        Specialization spec = persist(new Specialization(), s -> { s.setName("Spec " + name + tag); s.setDepartment(dept); });
        User u = user(name, User.Role.STUDENT);
        return persist(new Student(), s -> { s.setUser(u); s.setSpecialization(spec); s.setStatus("ACTIVE"); });
    }

    private void assign(Teacher t, CourseSection s) {
        persist(new TeacherCourseSection(), x -> { x.setTeacher(t); x.setCourseSection(s); x.setRole("PRIMARY"); });
    }

    private Enrollment enroll(Student st, CourseSection s, String status) {
        return persist(new Enrollment(), e -> { e.setStudent(st); e.setCourseSection(s); e.setStatus(status); });
    }

    private Assessment assessment(CourseSection s, String title, String weight) {
        return persist(new Assessment(), x -> {
            x.setCourseSection(s);
            x.setTitle(title);
            x.setType(Assessment.AssessmentType.HOMEWORK);
            x.setMaxPoints(new BigDecimal("10"));
            x.setWeight(new BigDecimal(weight));
        });
    }

    private Submission submit(Student st, Assessment x) {
        return persist(new Submission(), s -> {
            s.setStudent(st);
            s.setAssessment(x);
            s.setTextAnswer("answer");
            s.setSubmittedAt(LocalDateTime.of(2026, 9, 19, 10, 0));
            s.setStatus("SUBMITTED");
        });
    }
}
