package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.MeResponse;
import com.educationalproject.studentlms.dto.StudentViews.MyAssessment;
import com.educationalproject.studentlms.dto.StudentViews.MyEnrollment;
import com.educationalproject.studentlms.dto.StudentViews.OpenSection;
import com.educationalproject.studentlms.dto.TeacherRef;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Runs the student course views against the configured MySQL database with fresh test data.
 * Every test runs in a transaction that is rolled back, so nothing is saved.
 */
@SpringBootTest
@Transactional
class StudentCourseServiceDbTest {

    @Autowired StudentCourseService service;
    @Autowired CurrentUserService currentUserService;
    @Autowired EntityManager em;

    private String tag;
    private Department dept;
    private Semester fall;
    private Course cs;
    private Course ma;
    private Classroom room;
    private Student me;
    private String myEmail;
    private Teacher nigar;

    @BeforeEach
    void fixtures() {
        tag = UUID.randomUUID().toString().substring(0, 8);
        AcademicYear year = persist(new AcademicYear(), y -> y.setName("T-" + tag));
        fall = persist(new Semester(), s -> { s.setAcademicYear(year); s.setName("Fall " + tag); });
        dept = persist(new Department(), d -> { d.setName("Dept " + tag); d.setCode("D" + tag); });
        cs = course("CS", 4);
        ma = course("MA", 3);
        Building b = persist(new Building(), x -> x.setName("Bldg " + tag));
        room = persist(new Classroom(), c -> { c.setBuilding(b); c.setRoomNumber("101"); });
        me = student("me");
        myEmail = "me-" + tag + "@test.invalid";
        nigar = teacher("Huseynova");
    }

    // ---------- what the student could join ----------

    @Test
    void joinableLeavesOutWhatEnrollingWouldRefuse() {
        CourseSection mine = section(cs, "A", 30, "ACTIVE");
        schedule(mine, "MONDAY", "09:00", "10:30");
        enroll(me, mine, "ACTIVE");
        section(cs, "B", 30, "ACTIVE");
        CourseSection clash = section(course("CL", 3), "A", 30, "ACTIVE");
        schedule(clash, "MONDAY", "10:00", "11:00");
        CourseSection backToBack = section(course("BB", 3), "A", 30, "ACTIVE");
        schedule(backToBack, "MONDAY", "10:30", "12:00");
        CourseSection full = section(course("FU", 3), "A", 1, "ACTIVE");
        enroll(student("other"), full, "ACTIVE");
        enroll(me, section(course("DR", 3), "A", 30, "ACTIVE"), "DROPPED");
        CourseSection graded = section(course("GR", 3), "A", 30, "ACTIVE");
        graded.setGradesSubmittedAt(LocalDateTime.of(2027, 1, 20, 12, 0));
        section(ma, "A", null, "ACTIVE");
        flushAndClear();

        var joinable = service.openSections(myEmail, fall.getId(), null, true, null, null);

        assertThat(joinable.items()).extracting(s -> s.courseCode().substring(9)).containsExactly("BB", "MA");
        assertThat(joinable.total()).isEqualTo(2);
        assertThat(service.openSections(myEmail, fall.getId(), null, false, null, null).total()).isEqualTo(8);
    }

    @Test
    void openSemestersAreThoseWithOpenSections() {
        flushAndClear();
        assertThat(service.openSemesters(me.getUser().getEmail())).extracting(s -> s.id()).doesNotContain(fall.getId());

        section(cs, "A", 30, "ACTIVE");
        flushAndClear();
        assertThat(service.openSemesters(me.getUser().getEmail())).extracting(s -> s.id()).contains(fall.getId());
    }

    // ---------- /me ----------

    @Test
    void meShowsStudentId() {
        flushAndClear();

        MeResponse r = currentUserService.me(myEmail);

        assertThat(r.role()).isEqualTo("STUDENT");
        assertThat(r.studentId()).isEqualTo(me.getId());
        assertThat(r.teacherId()).isNull();
        assertThat(r.lastName()).isEqualTo("me");
    }

    @Test
    void meShowsTeacherId() {
        flushAndClear();

        MeResponse r = currentUserService.me("huseynova-" + tag + "@test.invalid");

        assertThat(r.role()).isEqualTo("TEACHER");
        assertThat(r.teacherId()).isEqualTo(nigar.getId());
        assertThat(r.studentId()).isNull();
    }

    // ---------- my enrollments ----------

    @Test
    void myEnrollmentsIncludeDroppedWithGradesAndTeacherIds() {
        CourseSection a = section(cs, "A", 30, "ACTIVE");
        CourseSection b = section(ma, "B", 30, "ACTIVE");
        b.setGradesSubmittedAt(java.time.LocalDateTime.of(2027, 1, 20, 12, 0));
        assign(nigar, a);
        Enrollment running = enroll(me, a, "ACTIVE");
        running.setFinalGrade(new BigDecimal("26.10"));
        running.setLetterGrade("F");
        Enrollment dropped = enroll(me, b, "DROPPED");
        dropped.setFinalGrade(new BigDecimal("72.50"));
        dropped.setLetterGrade("C");
        enroll(student("other"), a, "ACTIVE");
        flushAndClear();

        List<MyEnrollment> mine = service.myEnrollments(myEmail);

        assertThat(mine).extracting(e -> e.courseCode().substring(9), MyEnrollment::status)
                .containsExactly(tuple("CS", "ACTIVE"), tuple("MA", "DROPPED"));
        assertThat(mine.get(0).credits()).isEqualTo(4);
        assertThat(mine.get(0).teachers()).containsExactly(new TeacherRef(nigar.getId(), "Test Huseynova"));
        assertThat(mine.get(1).letterGrade()).isEqualTo("C");
        assertThat(mine.get(1).gradesSubmitted()).isTrue();
        // Not submitted yet: the saved grade is not shown.
        assertThat(mine.get(0).gradesSubmitted()).isFalse();
        assertThat(mine.get(0).letterGrade()).isNull();
        assertThat(mine.get(0).finalGrade()).isNull();
    }

    // ---------- open sections ----------

    @Test
    void openSectionsShowSeatsClassesAndMyStatus() {
        CourseSection a = section(cs, "A", 2, "ACTIVE");
        CourseSection full = section(ma, "F", 1, "ACTIVE");
        section(cs, "CLOSED", 30, "CLOSED");
        section(cs, "GONE", 30, "CANCELLED");
        assign(nigar, a);
        schedule(a, "WEDNESDAY", "11:00", "12:00");
        schedule(a, "MONDAY", "09:00", "10:30");
        enroll(me, a, "ACTIVE");
        enroll(student("x"), full, "ACTIVE");
        flushAndClear();

        List<OpenSection> open = service.openSections(myEmail, fall.getId(), null, false, null, null).items();

        assertThat(open).extracting(OpenSection::sectionCode).containsExactly("A", "F");
        OpenSection sa = open.get(0);
        assertThat(sa.enrolled()).isEqualTo(1);
        assertThat(sa.seatsLeft()).isEqualTo(1);
        assertThat(sa.myEnrollmentStatus()).isEqualTo("ACTIVE");
        assertThat(sa.teachers()).extracting(TeacherRef::id).containsExactly(nigar.getId());
        assertThat(sa.classes()).extracting(c -> c.dayOfWeek() + " " + c.startTime())
                .containsExactly("MONDAY 09:00", "WEDNESDAY 11:00");
        assertThat(sa.classes().get(0).roomNumber()).isEqualTo("101");
        OpenSection sf = open.get(1);
        assertThat(sf.seatsLeft()).isZero();
        assertThat(sf.myEnrollmentStatus()).isNull();
    }

    @Test
    void sectionWithoutCapacityHasNoSeatLimit() {
        section(cs, "A", null, "ACTIVE");
        flushAndClear();

        assertThat(service.openSections(myEmail, fall.getId(), null, false, null, null).items().get(0).seatsLeft()).isNull();
    }

    // ---------- my assessments ----------

    @Test
    void assessmentsSortedByDueDateWithMySubmissionOnly() {
        CourseSection a = section(cs, "A", 30, "ACTIVE");
        enroll(me, a, "ACTIVE");
        Student other = student("other");
        enroll(other, a, "ACTIVE");
        Assessment noDue = assessment(a, "Project", null);
        Assessment later = assessment(a, "Midterm", LocalDateTime.of(2026, 11, 1, 23, 59));
        Assessment soon = assessment(a, "HW1", LocalDateTime.of(2026, 9, 20, 23, 59));
        submit(me, soon, LocalDateTime.of(2026, 9, 21, 10, 0), "GRADED", new BigDecimal("8"), "Good");
        submit(other, later, LocalDateTime.of(2026, 10, 1, 10, 0), "SUBMITTED", null, null);
        flushAndClear();

        List<MyAssessment> list = service.myAssessments(myEmail, a.getId());

        assertThat(list).extracting(MyAssessment::title).containsExactly("HW1", "Midterm", "Project");
        assertThat(list.get(0).assessmentId()).isEqualTo(soon.getId());
        assertThat(list.get(0).submission().late()).isTrue();
        assertThat(list.get(0).submission().score()).isEqualByComparingTo("8");
        assertThat(list.get(0).submission().feedback()).isEqualTo("Good");
        assertThat(list.get(1).submission()).as("the other student's work is not shown").isNull();
        assertThat(list.get(2).dueDate()).isNull();
    }

    @Test
    void assessmentsOfSectionNotEnrolledInAreForbidden() {
        CourseSection a = section(cs, "A", 30, "ACTIVE");
        flushAndClear();

        assertThatThrownBy(() -> service.myAssessments(myEmail, a.getId()))
                .isInstanceOf(SecurityException.class)
                .hasMessage("You are not enrolled in this course section");
    }

    // ---------- helpers ----------

    private <T> T persist(T entity, Consumer<T> setup) {
        setup.accept(entity);
        em.persist(entity);
        return entity;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private Course course(String code, int credits) {
        return persist(new Course(), c -> {
            c.setDepartment(dept);
            c.setCourseCode("T" + tag + code);
            c.setCourseName("Course " + code);
            c.setCredits(credits);
        });
    }

    private CourseSection section(Course course, String code, Integer capacity, String status) {
        return persist(new CourseSection(), s -> {
            s.setCourse(course);
            s.setSemester(fall);
            s.setSectionCode(code);
            s.setCapacity(capacity);
            s.setStatus(status);
        });
    }

    private void schedule(CourseSection s, String day, String start, String end) {
        persist(new ClassSchedule(), c -> {
            c.setCourseSection(s);
            c.setClassroom(room);
            c.setDayOfWeek(day);
            c.setStartTime(LocalTime.parse(start));
            c.setEndTime(LocalTime.parse(end));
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
        persist(new TeacherCourseSection(), a -> { a.setTeacher(t); a.setCourseSection(s); a.setRole("PRIMARY"); });
    }

    private Enrollment enroll(Student st, CourseSection s, String status) {
        return persist(new Enrollment(), e -> { e.setStudent(st); e.setCourseSection(s); e.setStatus(status); });
    }

    private Assessment assessment(CourseSection s, String title, LocalDateTime due) {
        return persist(new Assessment(), a -> {
            a.setCourseSection(s);
            a.setTitle(title);
            a.setType(Assessment.AssessmentType.HOMEWORK);
            a.setMaxPoints(new BigDecimal("10"));
            a.setWeight(new BigDecimal("20"));
            a.setDueDate(due);
        });
    }

    private void submit(Student st, Assessment a, LocalDateTime at, String status, BigDecimal score, String feedback) {
        persist(new Submission(), s -> {
            s.setStudent(st);
            s.setAssessment(a);
            s.setTextAnswer("answer");
            s.setSubmittedAt(at);
            s.setStatus(status);
            s.setScore(score);
            s.setFeedback(feedback);
        });
    }
}
