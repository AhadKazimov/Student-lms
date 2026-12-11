package com.educationalproject.studentlms.repository;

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

    @BeforeEach
    void fixtures() {
        String tag = UUID.randomUUID().toString().substring(0, 8);

        AcademicYear year = new AcademicYear();
        year.setName("T-" + tag);
        em.persist(year);
        semester = semester(year, "Fall");
        otherSemester = semester(year, "Spring");

        Department dept = new Department();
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

    // ---------- helpers ----------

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
