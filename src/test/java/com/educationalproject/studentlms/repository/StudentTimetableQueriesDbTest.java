package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.AcademicYear;
import com.educationalproject.studentlms.entity.Attendance;
import com.educationalproject.studentlms.entity.Attendance.AttendanceStatus;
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
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.entity.User;
import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the student timetable and attendance queries against the configured MySQL database.
 * Every test runs in a transaction that is rolled back, so nothing is saved.
 */
@SpringBootTest
@Transactional
class StudentTimetableQueriesDbTest {

    @Autowired ClassScheduleRepository classScheduleRepository;
    @Autowired TeacherCourseSectionRepository teacherCourseSectionRepository;
    @Autowired AttendanceRepository attendanceRepository;
    @Autowired EntityManager em;

    private String tag;
    private Department dept;
    private Semester fall;
    private Semester spring;
    private Classroom room;
    private Student student;

    @BeforeEach
    void fixtures() {
        tag = UUID.randomUUID().toString().substring(0, 8);

        AcademicYear year = new AcademicYear();
        year.setName("T-" + tag);
        em.persist(year);
        fall = semester(year, "Fall");
        spring = semester(year, "Spring");

        dept = new Department();
        dept.setName("Test dept " + tag);
        dept.setCode("T" + tag);
        em.persist(dept);

        Building building = new Building();
        building.setName("Test building " + tag);
        em.persist(building);
        room = new Classroom();
        room.setBuilding(building);
        room.setRoomNumber("R1");
        em.persist(room);

        student = student("s1");
    }

    // ---------- weekly schedule ----------

    @Test
    void includesOnlyActivelyEnrolledSections() {
        CourseSection enrolled = section("A", fall);
        CourseSection dropped = section("B", fall);
        CourseSection notEnrolled = section("C", fall);
        schedule(enrolled, "MONDAY", "09:00", "10:30");
        schedule(dropped, "TUESDAY", "09:00", "10:30");
        schedule(notEnrolled, "WEDNESDAY", "09:00", "10:30");
        enroll(student, enrolled, "ACTIVE");
        enroll(student, dropped, "DROPPED");
        enroll(student("s2"), notEnrolled, "ACTIVE");
        flushAndClear();

        List<ClassSchedule> result = classScheduleRepository.findWeeklyScheduleForStudent(student.getId(), null);

        assertThat(result).extracting(cs -> cs.getCourseSection().getSectionCode()).containsExactly("A");
    }

    @Test
    void cancelledSectionLeavesTheTimetable() {
        CourseSection a = section("A", fall);
        CourseSection cancelled = section("B", fall);
        cancelled.setStatus("CANCELLED");
        schedule(a, "MONDAY", "09:00", "10:30");
        schedule(cancelled, "TUESDAY", "09:00", "10:30");
        enroll(student, a, "ACTIVE");
        enroll(student, cancelled, "ACTIVE");
        flushAndClear();

        assertThat(classScheduleRepository.findWeeklyScheduleForStudent(student.getId(), null))
                .extracting(cs -> cs.getCourseSection().getSectionCode()).containsExactly("A");
    }

    @Test
    void semesterFilterKeepsOnlyThatSemester() {
        CourseSection a = section("A", fall);
        CourseSection s = section("S", spring);
        schedule(a, "MONDAY", "09:00", "10:30");
        schedule(s, "MONDAY", "11:00", "12:00");
        enroll(student, a, "ACTIVE");
        enroll(student, s, "ACTIVE");
        flushAndClear();

        assertThat(classScheduleRepository.findWeeklyScheduleForStudent(student.getId(), null)).hasSize(2);
        assertThat(classScheduleRepository.findWeeklyScheduleForStudent(student.getId(), spring.getId()))
                .extracting(cs -> cs.getCourseSection().getSectionCode()).containsExactly("S");
    }

    @Test
    void loadsCourseRoomAndBuildingWithTheSchedule() {
        CourseSection a = section("A", fall);
        schedule(a, "MONDAY", "09:00", "10:30");
        enroll(student, a, "ACTIVE");
        flushAndClear();

        ClassSchedule cs = classScheduleRepository.findWeeklyScheduleForStudent(student.getId(), null).get(0);

        assertThat(Hibernate.isInitialized(cs.getCourseSection().getCourse())).isTrue();
        assertThat(Hibernate.isInitialized(cs.getCourseSection().getSemester())).isTrue();
        assertThat(Hibernate.isInitialized(cs.getClassroom().getBuilding())).isTrue();
    }

    // ---------- teachers of sections ----------

    @Test
    void findsTeachersOfTheGivenSectionsOnly() {
        CourseSection a = section("A", fall);
        CourseSection b = section("B", fall);
        CourseSection other = section("X", fall);
        assign(teacher("Huseynova"), a);
        assign(teacher("Aliyev"), a);
        assign(teacher("Mammadov"), b);
        assign(teacher("Nobody"), other);
        flushAndClear();

        List<TeacherCourseSection> result =
                teacherCourseSectionRepository.findWithTeachersBySectionIds(List.of(a.getId(), b.getId()));

        assertThat(result).extracting(t -> t.getTeacher().getUser().getLastName())
                .containsExactly("Huseynova", "Aliyev", "Mammadov");
    }

    // ---------- attendance ----------

    @Test
    void attendanceForGivenEnrollmentsNewestFirst() {
        CourseSection a = section("A", fall);
        ClassSchedule mon = schedule(a, "MONDAY", "09:00", "10:30");
        ClassSchedule wed = schedule(a, "WEDNESDAY", "09:00", "10:30");
        Enrollment mine = enroll(student, a, "ACTIVE");
        Enrollment theirs = enroll(student("s2"), a, "ACTIVE");
        mark(mine, mon, "2026-09-07", AttendanceStatus.PRESENT);
        mark(mine, wed, "2026-09-09", AttendanceStatus.LATE);
        mark(mine, mon, "2026-09-14", AttendanceStatus.ABSENT);
        mark(theirs, mon, "2026-09-07", AttendanceStatus.PRESENT);
        flushAndClear();

        List<Attendance> result = attendanceRepository.findWithScheduleByEnrollmentIds(List.of(mine.getId()));

        assertThat(result).extracting(at -> at.getDate().toString())
                .containsExactly("2026-09-14", "2026-09-09", "2026-09-07");
        assertThat(Hibernate.isInitialized(result.get(0).getSchedule())).isTrue();
    }

    // ---------- helpers ----------

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private Semester semester(AcademicYear year, String name) {
        Semester s = new Semester();
        s.setAcademicYear(year);
        s.setName(name);
        em.persist(s);
        return s;
    }

    private CourseSection section(String code, Semester semester) {
        Course course = new Course();
        course.setDepartment(dept);
        course.setCourseCode("T-" + tag + "-" + code);
        course.setCourseName("Test course " + code);
        course.setCredits(3);
        em.persist(course);
        CourseSection cs = new CourseSection();
        cs.setCourse(course);
        cs.setSemester(semester);
        cs.setSectionCode(code);
        cs.setStatus("ACTIVE");
        em.persist(cs);
        return cs;
    }

    private ClassSchedule schedule(CourseSection cs, String day, String start, String end) {
        ClassSchedule s = new ClassSchedule();
        s.setCourseSection(cs);
        s.setClassroom(room);
        s.setDayOfWeek(day);
        s.setStartTime(LocalTime.parse(start));
        s.setEndTime(LocalTime.parse(end));
        em.persist(s);
        return s;
    }

    private User user(String name, User.Role role) {
        User u = new User();
        u.setFirstName("Test");
        u.setLastName(name);
        u.setEmail(name.toLowerCase() + "-" + tag + "@test.invalid");
        u.setPasswordHash("x");
        u.setRole(role);
        em.persist(u);
        return u;
    }

    private Student student(String name) {
        Specialization spec = new Specialization();
        spec.setName("Test spec " + name + " " + tag);
        spec.setDepartment(dept);
        em.persist(spec);
        Student s = new Student();
        s.setUser(user(name, User.Role.STUDENT));
        s.setSpecialization(spec);
        s.setAdmissionYear(2026);
        s.setStatus("ACTIVE");
        em.persist(s);
        return s;
    }

    private Teacher teacher(String name) {
        Teacher t = new Teacher();
        t.setUser(user(name, User.Role.TEACHER));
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

    private Enrollment enroll(Student s, CourseSection cs, String status) {
        Enrollment e = new Enrollment();
        e.setStudent(s);
        e.setCourseSection(cs);
        e.setStatus(status);
        e.setEnrollmentDate(LocalDate.of(2026, 9, 1));
        em.persist(e);
        return e;
    }

    private void mark(Enrollment e, ClassSchedule s, String date, AttendanceStatus status) {
        Attendance a = new Attendance();
        a.setEnrollment(e);
        a.setSchedule(s);
        a.setDate(LocalDate.parse(date));
        a.setStatus(status);
        em.persist(a);
    }
}
