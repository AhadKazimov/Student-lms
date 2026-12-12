package com.educationalproject.studentlms.service;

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
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.TeacherCourseSection;
import com.educationalproject.studentlms.entity.User;
import jakarta.persistence.EntityManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Builds test records for database tests: every name carries a random tag, so tests never clash with real data
 * or each other. Use inside a test transaction that is rolled back.
 */
final class DbFixture {

    final EntityManager em;
    final String tag = UUID.randomUUID().toString().substring(0, 8);
    final Department dept;
    final Specialization spec;
    final AcademicYear year;
    final Semester fall;

    /** The record's version as the database has it now (after writing pending changes), as a screen would read it. */
    static Integer versionOf(EntityManager em, Class<?> type, Object id) {
        em.flush();
        Object entity = em.find(type, id);
        try {
            return (Integer) type.getMethod("getVersion").invoke(entity);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    DbFixture(EntityManager em) {
        this.em = em;
        year = persist(new AcademicYear(), y -> y.setName("T-" + tag));
        fall = persist(new Semester(), s -> {
            s.setAcademicYear(year);
            s.setName("Fall " + tag);
            s.setStartDate(LocalDate.of(2026, 9, 1));
            s.setEndDate(LocalDate.of(2027, 1, 15));
        });
        dept = persist(new Department(), d -> { d.setName("Dept " + tag); d.setCode("D" + tag); });
        spec = persist(new Specialization(), s -> { s.setName("Spec " + tag); s.setDepartment(dept); });
    }

    <T> T persist(T entity, Consumer<T> setup) {
        setup.accept(entity);
        em.persist(entity);
        return entity;
    }

    void flushAndClear() {
        em.flush();
        em.clear();
    }

    /** Sets who is logged in for the code under test (the audit log reads it). */
    static void loginAs(User u) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                u.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()))));
    }

    String email(String name) {
        return name.toLowerCase() + "-" + tag + "@test.invalid";
    }

    User user(String name, User.Role role) {
        return persist(new User(), u -> {
            u.setFirstName("Test");
            u.setLastName(name);
            u.setEmail(email(name));
            u.setPasswordHash("x");
            u.setRole(role);
        });
    }

    Teacher teacher(String name) {
        User u = user(name, User.Role.TEACHER);
        return persist(new Teacher(), t -> { t.setUser(u); t.setDepartment(dept); });
    }

    Student student(String name) {
        User u = user(name, User.Role.STUDENT);
        return persist(new Student(), s -> { s.setUser(u); s.setSpecialization(spec); s.setStatus("ACTIVE"); });
    }

    Course course(String code) {
        return persist(new Course(), c -> {
            c.setDepartment(dept);
            c.setCourseCode("T" + tag + code);
            c.setCourseName("Course " + code);
            c.setCredits(4);
        });
    }

    CourseSection section(Course course, String code) {
        return persist(new CourseSection(), s -> {
            s.setCourse(course);
            s.setSemester(fall);
            s.setSectionCode(code);
            s.setCapacity(30);
            s.setStatus("ACTIVE");
        });
    }

    Classroom room(String number) {
        Building b = persist(new Building(), x -> x.setName("Bldg " + number + " " + tag));
        return persist(new Classroom(), c -> { c.setBuilding(b); c.setRoomNumber(number); });
    }

    ClassSchedule schedule(CourseSection s, Classroom room, String day) {
        return persist(new ClassSchedule(), c -> {
            c.setCourseSection(s);
            c.setClassroom(room);
            c.setDayOfWeek(day);
            c.setStartTime(LocalTime.of(9, 0));
            c.setEndTime(LocalTime.of(10, 30));
        });
    }

    void assign(Teacher t, CourseSection s) {
        persist(new TeacherCourseSection(), x -> { x.setTeacher(t); x.setCourseSection(s); x.setRole("PRIMARY"); });
    }

    Enrollment enroll(Student st, CourseSection s, String status) {
        return persist(new Enrollment(), e -> { e.setStudent(st); e.setCourseSection(s); e.setStatus(status); });
    }

    Assessment assessment(CourseSection s, String title, String weight) {
        return persist(new Assessment(), x -> {
            x.setCourseSection(s);
            x.setTitle(title);
            x.setType(Assessment.AssessmentType.HOMEWORK);
            x.setMaxPoints(new BigDecimal("10"));
            x.setWeight(new BigDecimal(weight));
        });
    }
}
