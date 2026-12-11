package com.educationalproject.studentlms.repository;

import java.util.List;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.AcademicYear;
import com.educationalproject.studentlms.entity.Building;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.Classroom;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Semester;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the real room-conflict query against the configured MySQL database.
 * Every test runs in a transaction that is rolled back, so nothing is saved.
 */
@SpringBootTest
@Transactional
class ClassScheduleRepositoryDbTest {

    @Autowired ClassScheduleRepository repository;
    @Autowired EntityManager em;

    private Classroom room;
    private Classroom otherRoom;
    private Semester semester;
    private Semester otherSemester;
    private Course course;
    private CourseSection section;
    private Department dept;
    private String tag;

    @BeforeEach
    void fixtures() {
        tag = UUID.randomUUID().toString().substring(0, 8);

        AcademicYear year = new AcademicYear();
        year.setName("T-" + tag);
        em.persist(year);
        semester = semester(year, "Fall");
        otherSemester = semester(year, "Spring");

        dept = new Department();
        dept.setName("Test dept " + tag);
        dept.setCode("T" + tag);
        em.persist(dept);

        course = new Course();
        course.setDepartment(dept);
        course.setCourseCode("T-" + tag);
        course.setCourseName("Test course");
        course.setCredits(3);
        em.persist(course);
        section = section(semester, "A");

        Building building = new Building();
        building.setName("Test building " + tag);
        em.persist(building);
        room = classroom(building, "R1");
        otherRoom = classroom(building, "R2");

        // Existing booking: room R1, Monday 09:00-10:30, fall semester
        schedule(section, room, "MONDAY", "09:00", "10:30");
        em.flush();
    }

    @ParameterizedTest(name = "{0}-{1} -> {2} conflict(s)")
    @CsvSource({
            "09:00, 10:30, 1",   // same slot
            "10:00, 11:00, 1",   // overlaps the end
            "08:00, 09:30, 1",   // overlaps the start
            "09:30, 10:00, 1",   // inside
            "08:00, 12:00, 1",   // covers it
            "10:30, 12:00, 0",   // starts when it ends (back to back)
            "07:30, 09:00, 0",   // ends when it starts (back to back)
            "13:00, 14:00, 0",   // later the same day
    })
    void overlapRules(String start, String end, int expected) {
        assertThat(repository.findRoomConflicts(room.getId(), "MONDAY", semester.getId(),
                LocalTime.parse(start), LocalTime.parse(end))).hasSize(expected);
    }

    @Test
    void otherDayIsFree() {
        assertThat(repository.findRoomConflicts(room.getId(), "TUESDAY", semester.getId(),
                LocalTime.of(9, 0), LocalTime.of(10, 30))).isEmpty();
    }

    @Test
    void otherRoomIsFree() {
        assertThat(repository.findRoomConflicts(otherRoom.getId(), "MONDAY", semester.getId(),
                LocalTime.of(9, 0), LocalTime.of(10, 30))).isEmpty();
    }

    @Test
    void otherSemesterIsFree() {
        assertThat(repository.findRoomConflicts(room.getId(), "MONDAY", otherSemester.getId(),
                LocalTime.of(9, 0), LocalTime.of(10, 30))).isEmpty();
    }

    @Test
    void returnsEveryConflictInTimeOrder() {
        schedule(section(semester, "B"), room, "MONDAY", "11:00", "12:00");
        em.flush();

        assertThat(repository.findRoomConflicts(room.getId(), "MONDAY", semester.getId(),
                        LocalTime.of(8, 0), LocalTime.of(13, 0)))
                .extracting(cs -> cs.getStartTime().toString())
                .containsExactly("09:00", "11:00");
    }

    // ---------- same section, any room ----------

    @Test
    void sectionClashIsFoundInAnyRoom() {
        // section already meets Monday 09:00-10:30 in R1; a second meeting in R2 at 10:00 clashes
        assertThat(repository.findSectionConflicts(section.getId(), "MONDAY", LocalTime.of(10, 0), LocalTime.of(11, 0)))
                .hasSize(1);
    }

    @Test
    void otherSectionHasNoSectionClash() {
        CourseSection b = section(semester, "B");
        em.flush();
        assertThat(repository.findSectionConflicts(b.getId(), "MONDAY", LocalTime.of(9, 0), LocalTime.of(10, 30)))
                .isEmpty();
    }

    // ---------- teacher busy elsewhere ----------

    @Test
    void teacherOfSectionBusyInAnotherSectionIsFound() {
        Teacher t = teacher("t1");
        assign(t, section);                       // teaches A: Monday 09:00-10:30
        CourseSection b = section(semester, "B");
        assign(t, b);
        em.flush();

        // booking B on Monday 10:00-11:00 (another room) clashes with A for this teacher
        List<TeacherScheduleConflict> found = repository.findTeacherConflicts(
                b.getId(), semester.getId(), "MONDAY", LocalTime.of(10, 0), LocalTime.of(11, 0));

        assertThat(found).singleElement().satisfies(c -> {
            assertThat(c.teacher().getId()).isEqualTo(t.getId());
            assertThat(c.existing().getCourseSection().getId()).isEqualTo(section.getId());
        });
    }

    @Test
    void teacherBackToBackIsFine() {
        Teacher t = teacher("t1");
        assign(t, section);
        CourseSection b = section(semester, "B");
        assign(t, b);
        em.flush();

        assertThat(repository.findTeacherConflicts(b.getId(), semester.getId(), "MONDAY",
                LocalTime.of(10, 30), LocalTime.of(12, 0))).isEmpty();
    }

    @Test
    void differentTeacherIsNotAConflict() {
        assign(teacher("t1"), section);
        CourseSection b = section(semester, "B");
        assign(teacher("t2"), b);
        em.flush();

        assertThat(repository.findTeacherConflicts(b.getId(), semester.getId(), "MONDAY",
                LocalTime.of(9, 0), LocalTime.of(10, 30))).isEmpty();
    }

    @Test
    void sameTeacherInAnotherSemesterIsNotAConflict() {
        Teacher t = teacher("t1");
        assign(t, section);
        CourseSection spring = section(otherSemester, "S");
        assign(t, spring);
        em.flush();

        assertThat(repository.findTeacherConflicts(spring.getId(), otherSemester.getId(), "MONDAY",
                LocalTime.of(9, 0), LocalTime.of(10, 30))).isEmpty();
    }

    // ---------- assigning a busy teacher ----------

    @Test
    void assigningTeacherWhoseClassesOverlapIsFound() {
        Teacher t = teacher("t1");
        CourseSection b = section(semester, "B");
        schedule(b, otherRoom, "MONDAY", "10:00", "11:00");
        assign(t, b);
        em.flush();

        // section A meets Monday 09:00-10:30, which overlaps the teacher's B class 10:00-11:00
        List<ScheduleClash> clashes = repository.findAssignmentClashes(t.getId(), section.getId());

        assertThat(clashes).singleElement().satisfies(c -> {
            assertThat(c.sectionSchedule().getCourseSection().getId()).isEqualTo(section.getId());
            assertThat(c.teacherSchedule().getCourseSection().getId()).isEqualTo(b.getId());
        });
    }

    @Test
    void assigningTeacherWithoutOverlapIsFine() {
        Teacher t = teacher("t1");
        CourseSection b = section(semester, "B");
        schedule(b, otherRoom, "MONDAY", "10:30", "12:00");
        CourseSection c = section(semester, "C");
        schedule(c, otherRoom, "TUESDAY", "09:00", "10:30");
        assign(t, b);
        assign(t, c);
        em.flush();

        assertThat(repository.findAssignmentClashes(t.getId(), section.getId())).isEmpty();
    }

    // ---------- helpers ----------

    private Teacher teacher(String name) {
        User u = new User();
        u.setFirstName("Test");
        u.setLastName(name);
        u.setEmail(name + "-" + tag + "@test.invalid");
        u.setPasswordHash("x");
        u.setRole(User.Role.TEACHER);
        em.persist(u);
        Teacher t = new Teacher();
        t.setUser(u);
        t.setDepartment(dept);
        em.persist(t);
        return t;
    }

    private void assign(Teacher t, CourseSection cs) {
        TeacherCourseSection tcs = new TeacherCourseSection();
        tcs.setTeacher(t);
        tcs.setCourseSection(cs);
        tcs.setRole("PRIMARY");
        em.persist(tcs);
    }

    private Semester semester(AcademicYear year, String name) {
        Semester s = new Semester();
        s.setAcademicYear(year);
        s.setName(name);
        em.persist(s);
        return s;
    }

    private CourseSection section(Semester s, String code) {
        CourseSection cs = new CourseSection();
        cs.setCourse(course);
        cs.setSemester(s);
        cs.setSectionCode(code);
        cs.setStatus("ACTIVE");
        em.persist(cs);
        return cs;
    }

    private Classroom classroom(Building building, String number) {
        Classroom c = new Classroom();
        c.setBuilding(building);
        c.setRoomNumber(number);
        em.persist(c);
        return c;
    }

    private void schedule(CourseSection cs, Classroom c, String day, String start, String end) {
        ClassSchedule s = new ClassSchedule();
        s.setCourseSection(cs);
        s.setClassroom(c);
        s.setDayOfWeek(day);
        s.setStartTime(LocalTime.parse(start));
        s.setEndTime(LocalTime.parse(end));
        em.persist(s);
    }
}
