package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AttendanceRequest;
import com.educationalproject.studentlms.dto.AuditViews.AuditPage;
import com.educationalproject.studentlms.dto.AuditViews.AuditView;
import com.educationalproject.studentlms.dto.GradeSubmissionRequest;
import com.educationalproject.studentlms.entity.AcademicYear;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.AuditEntry;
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
 * The audit log against the configured MySQL database: what the services record, and how the admin reads it.
 * Every test runs in a transaction that is rolled back, so nothing is saved.
 */
@SpringBootTest
@Transactional
class AuditDbTest {

    @Autowired SubmissionService submissions;
    @Autowired AttendanceService attendance;
    @Autowired GradeCalculationService grades;
    @Autowired AdminAcademicService admin;
    @Autowired AuditQueryService query;
    @Autowired EntityManager em;

    private String tag;
    private Department dept;
    private Semester fall;
    private Classroom room;
    private Teacher nigar;
    private CourseSection a;
    private Student ali;
    private Enrollment aliInA;
    private Assessment hw;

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
        a = section(course("CS"), "A");
        assign(nigar, a);
        ali = student("Aliyev");
        aliInA = enroll(ali, a, "ACTIVE");
        hw = assessment(a, "HW1", "100");
        loginAs(nigar.getUser());
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void gradingIsRecordedWithWhoWhatAndBeforeAndAfter() {
        Submission sub = submit(ali, hw);

        submissions.grade(email(nigar.getUser()), gradeRequest(sub, "8", "good"));

        AuditView e = only(query.search(a.getId(), null, null, null, null, null, null));
        assertThat(e.action()).isEqualTo("GRADE_GIVEN");
        assertThat(e.entityType()).isEqualTo("submission");
        assertThat(e.entityId()).isEqualTo(sub.getId());
        assertThat(e.actorUserId()).isEqualTo(nigar.getUser().getId());
        assertThat(e.actorEmail()).isEqualTo(email(nigar.getUser()));
        assertThat(e.actorRole()).isEqualTo("TEACHER");
        assertThat(e.subjectUserId()).isEqualTo(ali.getUser().getId());
        assertThat(e.subjectName()).isEqualTo("Test Aliyev");
        assertThat(e.sectionId()).isEqualTo(a.getId());
        assertThat(e.section()).isEqualTo("T" + tag + "CS-A (Fall " + tag + ")");
        assertThat(e.details().get("before").get("score").isNull()).isTrue();
        assertThat(e.details().get("before").get("status").asString()).isEqualTo("SUBMITTED");
        assertThat(e.details().get("after").get("score").decimalValue()).isEqualByComparingTo("8");
        assertThat(e.details().get("after").get("feedback").asString()).isEqualTo("good");
        assertThat(e.details().get("assessment").asString()).isEqualTo("HW1");
        assertThat(e.at()).isNotNull();
    }

    @Test
    void changingAGradeIsRecordedButSavingTheSameGradeAgainIsNot() {
        Submission sub = submit(ali, hw);
        String teacher = email(nigar.getUser());
        submissions.grade(teacher, gradeRequest(sub, "8", "good"));
        submissions.grade(teacher, gradeRequest(sub, "8.00", "good"));
        submissions.grade(teacher, gradeRequest(sub, "9", "better"));

        List<AuditView> items = query.search(a.getId(), null, null, null, null, null, null).items();

        assertThat(items).extracting(AuditView::action).containsExactly("GRADE_CHANGED", "GRADE_GIVEN");
        AuditView changed = items.get(0);
        assertThat(changed.details().get("before").get("score").decimalValue()).isEqualByComparingTo("8");
        assertThat(changed.details().get("after").get("score").decimalValue()).isEqualByComparingTo("9");
        assertThat(changed.details().get("after").get("feedback").asString()).isEqualTo("better");
    }

    @Test
    void aRefusedChangeLeavesNoEntry() {
        Submission sub = submit(ali, hw);

        assertThatThrownBy(() -> submissions.grade(email(nigar.getUser()), gradeRequest(sub, "101", null)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(query.search(a.getId(), null, null, null, null, null, null).total()).isZero();
    }

    @Test
    void attendanceMarksAndCorrectionsAreRecorded() {
        ClassSchedule mon = schedule(a, "MONDAY");
        String teacher = email(nigar.getUser());

        attendance.markAttendance(teacher, mark(mon, "2026-09-07", "PRESENT"));
        attendance.markAttendance(teacher, mark(mon, "2026-09-07", "PRESENT"));
        attendance.markAttendance(teacher, mark(mon, "2026-09-07", "LATE"));

        List<AuditView> items = query.search(a.getId(), null, null, null, null, null, null).items();
        assertThat(items).extracting(AuditView::action).containsExactly("ATTENDANCE_CHANGED", "ATTENDANCE_MARKED");
        assertThat(items.get(0).details().get("before").get("status").asString()).isEqualTo("PRESENT");
        assertThat(items.get(0).details().get("after").get("status").asString()).isEqualTo("LATE");
        assertThat(items.get(0).details().get("date").asString()).isEqualTo("2026-09-07");
        assertThat(items.get(1).details().has("before")).isFalse();
    }

    @Test
    void finalGradesAreRecordedOnlyWhenTheyChange() {
        Submission sub = submit(ali, hw);
        String teacher = email(nigar.getUser());
        submissions.grade(teacher, gradeRequest(sub, "9", null));

        grades.teacherCalculateAll(teacher, a.getId());
        grades.teacherCalculateAll(teacher, a.getId());

        AuditView e = only(query.search(a.getId(), null, "FINAL_GRADE_SET", null, null, null, null));
        assertThat(e.entityId()).isEqualTo(aliInA.getId());
        assertThat(e.details().get("before").get("letterGrade").isNull()).isTrue();
        assertThat(e.details().get("after").get("finalGrade").decimalValue()).isEqualByComparingTo("90");
    }

    @Test
    void droppingAndReinstatingAreRecordedAsTheAdmin() {
        User adminUser = user("Admin", User.Role.ADMIN);
        loginAs(adminUser);

        admin.dropEnrollment(aliInA.getId());
        admin.reinstateEnrollment(aliInA.getId(), false);

        List<AuditView> items = query.search(a.getId(), null, null, null, null, null, null).items();
        assertThat(items).extracting(AuditView::action).containsExactly("ENROLLMENT_REINSTATED", "ENROLLMENT_DROPPED");
        assertThat(items).allSatisfy(e -> {
            assertThat(e.actorRole()).isEqualTo("ADMIN");
            assertThat(e.actorUserId()).isEqualTo(adminUser.getId());
            assertThat(e.subjectUserId()).isEqualTo(ali.getUser().getId());
        });
    }

    @Test
    void userFilterMatchesWhoActedAndWhomItWasAbout() {
        Student bob = student("Babayev");
        enroll(bob, a, "ACTIVE");
        String teacher = email(nigar.getUser());
        submissions.grade(teacher, gradeRequest(submit(ali, hw), "8", null));
        submissions.grade(teacher, gradeRequest(submit(bob, hw), "7", null));

        assertThat(query.search(null, ali.getUser().getId(), null, null, null, null, null).items())
                .singleElement().satisfies(e -> assertThat(e.subjectUserId()).isEqualTo(ali.getUser().getId()));
        assertThat(query.search(null, nigar.getUser().getId(), null, null, null, null, null).total()).isEqualTo(2);
    }

    @Test
    void filtersByActionAndDatesAndPagesNewestFirst() {
        entry("GRADE_GIVEN", LocalDateTime.of(2026, 10, 1, 9, 0));
        entry("GRADE_CHANGED", LocalDateTime.of(2026, 10, 2, 23, 59));
        entry("GRADE_CHANGED", LocalDateTime.of(2026, 10, 3, 0, 0));
        flushAndClear();

        assertThat(query.search(a.getId(), null, "grade_changed", null, null, null, null).total()).isEqualTo(2);
        assertThat(query.search(a.getId(), null, null, "2026-10-02", "2026-10-02", null, null).items())
                .extracting(AuditView::action).containsExactly("GRADE_CHANGED");
        assertThat(query.search(a.getId(), null, null, "2026-10-02", null, null, null).total()).isEqualTo(2);

        AuditPage first = query.search(a.getId(), null, null, null, null, 0, 2);
        AuditPage second = query.search(a.getId(), null, null, null, null, 1, 2);
        assertThat(first.total()).isEqualTo(3);
        assertThat(first.items()).extracting(e -> e.at().getDayOfMonth()).containsExactly(3, 2);
        assertThat(second.items()).extracting(e -> e.at().getDayOfMonth()).containsExactly(1);
    }

    @Test
    void badFiltersAreRefused() {
        assertThatThrownBy(() -> query.search(null, null, null, "2026-10-05", "2026-10-01", null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("to must not be before from");
        assertThatThrownBy(() -> query.search(null, null, null, "yesterday", null, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith("from must be a date");
        assertThatThrownBy(() -> query.search(null, null, null, null, null, null, 0))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("size must be between 1 and 200");
        assertThatThrownBy(() -> query.search(null, null, null, null, null, -1, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("page must be 0 or more");
    }

    // ---------- helpers ----------

    private AuditView only(AuditPage page) {
        assertThat(page.items()).hasSize(1);
        return page.items().get(0);
    }

    private void loginAs(User u) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                u.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))));
    }

    private static String email(User u) {
        return u.getEmail();
    }

    private void entry(String action, LocalDateTime at) {
        persist(new AuditEntry(), e -> {
            e.setCreatedAt(at);
            e.setAction(action);
            e.setEntityType("submission");
            e.setCourseSectionId(a.getId());
        });
    }

    private GradeSubmissionRequest gradeRequest(Submission s, String score, String feedback) {
        GradeSubmissionRequest r = new GradeSubmissionRequest();
        r.setSubmissionId(s.getId());
        r.setScore(new BigDecimal(score));
        r.setFeedback(feedback);
        r.setVersion(DbFixture.versionOf(em, Submission.class, s.getId()));
        return r;
    }

    private AttendanceRequest mark(ClassSchedule s, String date, String status) {
        AttendanceRequest r = new AttendanceRequest();
        r.setScheduleId(s.getId());
        r.setStudentId(ali.getId());
        r.setDate(date);
        r.setStatus(status);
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
