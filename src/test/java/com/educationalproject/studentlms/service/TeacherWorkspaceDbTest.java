package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AttendanceRequest;
import com.educationalproject.studentlms.dto.TeacherViews.AssessmentSubmissions;
import com.educationalproject.studentlms.dto.TeacherViews.ClassGrade;
import com.educationalproject.studentlms.dto.TeacherViews.ClassMeeting;
import com.educationalproject.studentlms.dto.TeacherViews.MyRatings;
import com.educationalproject.studentlms.dto.TeacherViews.MySection;
import com.educationalproject.studentlms.dto.TeacherViews.SectionAssessments;
import com.educationalproject.studentlms.entity.Attendance;
import com.educationalproject.studentlms.entity.TeacherFeedback;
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
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Runs the teacher views, whole-class grading and attendance correction against the configured MySQL
 * database with fresh test data. Every test runs in a transaction that is rolled back, so nothing is saved.
 */
@SpringBootTest
@Transactional
class TeacherWorkspaceDbTest {

    @Autowired TeacherWorkspaceService workspace;
    @Autowired GradeCalculationService grades;
    @Autowired AttendanceService attendance;
    @Autowired EntityManager em;

    private String tag;
    private Department dept;
    private Semester fall;
    private Course cs;
    private Course ma;
    private Classroom room;
    private Teacher nigar;
    private String nigarEmail;
    private CourseSection a;
    private Student ali;
    private Student bob;
    private Student gone;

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
        cs = course("CS", 4);
        ma = course("MA", 3);
        Building b = persist(new Building(), x -> x.setName("Bldg " + tag));
        room = persist(new Classroom(), c -> { c.setBuilding(b); c.setRoomNumber("101"); });
        nigar = teacher("Huseynova");
        nigarEmail = "huseynova-" + tag + "@test.invalid";
        a = section(cs, "A", 30, "ACTIVE");
        assign(nigar, a);
        ali = student("Aliyev");
        bob = student("Babayev");
        gone = student("Gone");
        enroll(ali, a, "ACTIVE");
        enroll(bob, a, "ACTIVE");
        enroll(gone, a, "DROPPED");
    }

    @Test
    void mySectionsShowOnlyMineWithStudentsAndClassTimes() {
        CourseSection notMine = section(ma, "B", 30, "ACTIVE");
        assign(teacher("Other"), notMine);
        ClassSchedule mon = schedule(a, "MONDAY", "09:00", "10:30");
        flushAndClear();

        List<MySection> mine = workspace.mySections(nigarEmail);

        assertThat(mine).extracting(MySection::courseSectionId).containsExactly(a.getId());
        assertThat(mine.get(0).activeStudents()).isEqualTo(2);
        assertThat(mine.get(0).myRole()).isEqualTo("PRIMARY");
        assertThat(mine.get(0).semesterStart()).isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(mine.get(0).classes()).singleElement()
                .satisfies(c -> assertThat(c.scheduleId()).isEqualTo(mon.getId()));
    }

    @Test
    void studentsListActiveFirstThenByName() {
        flushAndClear();

        assertThat(workspace.students(nigarEmail, a.getId()))
                .extracting(s -> s.lastName() + "/" + s.status())
                .containsExactly("Aliyev/ACTIVE", "Babayev/ACTIVE", "Gone/DROPPED");
    }

    @Test
    void studentsShowTheGradeOnWorkGradedSoFar() {
        Assessment hw = assessment(a, "HW1", null, "30");
        Assessment quiz = assessment(a, "Quiz", null, "10");
        LocalDateTime at = LocalDateTime.of(2026, 9, 19, 10, 0);
        submit(ali, hw, at, "GRADED", new BigDecimal("9"), "ok");
        submit(ali, quiz, at, "GRADED", new BigDecimal("5"), "ok");
        submit(bob, hw, at, "SUBMITTED", null, null);
        flushAndClear();

        var list = workspace.students(nigarEmail, a.getId());

        // 27 of 30 and 5 of 10: 32 of the 40% graded.
        assertThat(list.get(0).gradeSoFar()).isEqualByComparingTo("80");
        assertThat(list.get(0).gradeSoFarLetter()).isEqualTo("B");
        assertThat(list.get(1).gradeSoFar()).isNull();
    }

    @Test
    void everyListOrdersStudentsByLastName() {
        // First name Zara, last name Aaa: first by last name, last by first name.
        Student zara = student("Aaa");
        zara.getUser().setFirstName("Zara");
        enroll(zara, a, "ACTIVE");
        Assessment hw = assessment(a, "HW1", null, "30");
        ClassSchedule mon = schedule(a, "MONDAY", "09:00", "10:30");
        flushAndClear();

        assertThat(workspace.students(nigarEmail, a.getId()).get(0).lastName()).isEqualTo("Aaa");
        assertThat(workspace.submissions(nigarEmail, hw.getId()).rows().get(0).studentName()).isEqualTo("Zara Aaa");
        assertThat(workspace.classMeeting(nigarEmail, mon.getId(), "2026-09-07").students().get(0).studentName())
                .isEqualTo("Zara Aaa");
    }

    @Test
    void anotherTeachersSectionIsForbidden() {
        CourseSection notMine = section(ma, "B", 30, "ACTIVE");
        flushAndClear();

        assertThatThrownBy(() -> workspace.students(nigarEmail, notMine.getId()))
                .isInstanceOf(SecurityException.class)
                .hasMessage("You do not teach this course section");
    }

    @Test
    void assessmentsCountSubmissionsAndShowTheWeightLeft() {
        Assessment hw = assessment(a, "HW1", LocalDateTime.of(2026, 9, 20, 23, 59), "30");
        assessment(a, "Exam", null, "40");
        submit(ali, hw, LocalDateTime.of(2026, 9, 19, 10, 0), "GRADED", new BigDecimal("9"), "ok");
        submit(bob, hw, LocalDateTime.of(2026, 9, 21, 10, 0), "SUBMITTED", null, null);
        flushAndClear();

        SectionAssessments r = workspace.assessments(nigarEmail, a.getId());

        assertThat(r.totalWeight()).isEqualByComparingTo("70");
        assertThat(r.weightLeft()).isEqualByComparingTo("30");
        assertThat(r.activeStudents()).isEqualTo(2);
        assertThat(r.assessments()).extracting(x -> x.title() + ":" + x.submitted() + "/" + x.graded())
                .containsExactly("HW1:2/1", "Exam:0/0");
    }

    @Test
    void submissionsListEveryActiveStudentAndDroppedOnesWhoSubmitted() {
        Assessment hw = assessment(a, "HW1", LocalDateTime.of(2026, 9, 20, 23, 59), "30");
        submit(bob, hw, LocalDateTime.of(2026, 9, 21, 10, 0), "SUBMITTED", null, null);
        submit(gone, hw, LocalDateTime.of(2026, 9, 18, 10, 0), "SUBMITTED", null, null);
        flushAndClear();

        AssessmentSubmissions r = workspace.submissions(nigarEmail, hw.getId());

        assertThat(r.rows()).extracting(x -> x.studentName() + ":" + x.status() + ":" + x.late())
                .containsExactly("Test Aliyev:null:false", "Test Babayev:SUBMITTED:true", "Test Gone:SUBMITTED:false");
        assertThat(r.assessment().submitted()).isEqualTo(2);
    }

    @Test
    void classMeetingListsActiveStudentsWithTheirMarks() {
        ClassSchedule mon = schedule(a, "MONDAY", "09:00", "10:30");
        flushAndClear();
        attendance.markAttendance(nigarEmail, mark(mon, ali, "2026-09-07", "late", "bus"));

        ClassMeeting m = workspace.classMeeting(nigarEmail, mon.getId(), "2026-09-07");

        assertThat(m.students()).extracting(r -> r.studentName() + ":" + r.status())
                .containsExactly("Test Aliyev:LATE", "Test Babayev:null");
        assertThat(m.students().get(0).note()).isEqualTo("bus");
    }

    @Test
    void classMeetingOnTheWrongWeekdayIsRefused() {
        ClassSchedule mon = schedule(a, "MONDAY", "09:00", "10:30");
        flushAndClear();

        assertThatThrownBy(() -> workspace.classMeeting(nigarEmail, mon.getId(), "2026-09-08"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("date 2026-09-08 is a TUESDAY, but this class meets on MONDAY");
    }

    @Test
    void markingTwiceCorrectsTheMarkInTheDatabase() {
        ClassSchedule mon = schedule(a, "MONDAY", "09:00", "10:30");
        flushAndClear();

        attendance.markAttendance(nigarEmail, mark(mon, ali, "2026-09-07", "absent", null));
        String second = attendance.markAttendance(nigarEmail, mark(mon, ali, "2026-09-07", "present", "was there"));
        em.flush();
        em.clear();

        assertThat(second).startsWith("Attendance changed: PRESENT");
        List<Attendance> rows = em.createQuery(
                "select x from Attendance x where x.schedule.id = :s", Attendance.class)
                .setParameter("s", mon.getId()).getResultList();
        assertThat(rows).singleElement().satisfies(x -> {
            assertThat(x.getStatus()).isEqualTo(Attendance.AttendanceStatus.PRESENT);
            assertThat(x.getNote()).isEqualTo("was there");
        });
    }

    @Test
    void calculateGradesSavesEveryActiveStudent() {
        Assessment hw = assessment(a, "HW1", null, "40");
        Assessment exam = assessment(a, "Exam", null, "60");
        submit(ali, hw, LocalDateTime.of(2026, 9, 19, 10, 0), "GRADED", new BigDecimal("10"), null);
        submit(ali, exam, LocalDateTime.of(2026, 9, 19, 10, 0), "GRADED", new BigDecimal("5"), null);
        flushAndClear();

        List<ClassGrade> result = grades.teacherCalculateAll(nigarEmail, a.getId());
        em.flush();
        em.clear();

        assertThat(result).extracting(g -> g.studentName() + ":" + g.finalGrade().stripTrailingZeros().toPlainString())
                .containsExactly("Test Aliyev:70", "Test Babayev:0");
        BigDecimal saved = em.createQuery("select e.finalGrade from Enrollment e where e.student.id = :s and e.courseSection.id = :c",
                BigDecimal.class).setParameter("s", ali.getId()).setParameter("c", a.getId()).getSingleResult();
        assertThat(saved).isEqualByComparingTo("70");
    }

    @Test
    void calculateGradesNeedsWeightsOfExactlyHundred() {
        assessment(a, "HW1", null, "40");
        flushAndClear();

        assertThatThrownBy(() -> grades.teacherCalculateAll(nigarEmail, a.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sum to 40");
    }

    @Test
    void ratingsAreAveragedWithoutStudentNames() {
        rate(ali, 5, "Great");
        rate(bob, 4, null);
        flushAndClear();

        MyRatings r = workspace.myRatings(nigarEmail);

        assertThat(r.count()).isEqualTo(2);
        assertThat(r.average()).isEqualByComparingTo("4.5");
        assertThat(r.ratings()).extracting(x -> x.rating()).containsExactlyInAnyOrder(5, 4);
    }

    private AttendanceRequest mark(ClassSchedule s, Student st, String date, String status, String note) {
        AttendanceRequest r = new AttendanceRequest();
        r.setScheduleId(s.getId());
        r.setStudentId(st.getId());
        r.setDate(date);
        r.setStatus(status);
        r.setNote(note);
        return r;
    }

    private void rate(Student st, int rating, String comment) {
        persist(new TeacherFeedback(), f -> {
            f.setTeacher(nigar);
            f.setStudent(st);
            f.setCourseSection(a);
            f.setRating(rating);
            f.setComment(comment);
        });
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

    private ClassSchedule schedule(CourseSection s, String day, String start, String end) {
        return persist(new ClassSchedule(), c -> {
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

    private Assessment assessment(CourseSection s, String title, LocalDateTime due, String weight) {
        return persist(new Assessment(), a -> {
            a.setCourseSection(s);
            a.setTitle(title);
            a.setType(Assessment.AssessmentType.HOMEWORK);
            a.setMaxPoints(new BigDecimal("10"));
            a.setWeight(new BigDecimal(weight));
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
