package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AdminViews.ClassroomView;
import com.educationalproject.studentlms.dto.AdminViews.ScheduleView;
import com.educationalproject.studentlms.dto.AdminViews.SectionView;
import com.educationalproject.studentlms.dto.TeacherRef;
import com.educationalproject.studentlms.entity.AcademicYear;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs the admin lists against the configured MySQL database with fresh test data.
 * Every test runs in a transaction that is rolled back, so nothing is saved.
 */
@SpringBootTest
@Transactional
class AdminCatalogServiceDbTest {

    @Autowired AdminCatalogService catalog;
    @Autowired AdminAcademicService academic;
    @Autowired EntityManager em;

    private String tag;
    private Department dept;
    private Semester fall;
    private Semester spring;
    private Course cs;
    private Course ma;
    private Building building;
    private Classroom r2;
    private Classroom r1;

    @BeforeEach
    void fixtures() {
        tag = UUID.randomUUID().toString().substring(0, 8);
        AcademicYear year = persist(new AcademicYear(), y -> y.setName("T-" + tag));
        fall = persist(new Semester(), s -> { s.setAcademicYear(year); s.setName("Fall " + tag); });
        spring = persist(new Semester(), s -> { s.setAcademicYear(year); s.setName("Spring " + tag); });
        dept = persist(new Department(), d -> { d.setName("Dept " + tag); d.setCode("D" + tag); });
        ma = course("MA");
        cs = course("CS");
        building = persist(new Building(), b -> b.setName("Bldg " + tag));
        r2 = room("R2");
        r1 = room("R1");
    }

    @Test
    void sectionsShowActiveEnrollmentCountAndTeachers() {
        CourseSection a = section(cs, fall, "A", 30);
        Teacher t = teacher("Huseynova");
        assign(t, a);
        enroll(student("s1"), a, "ACTIVE");
        enroll(student("s2"), a, "ACTIVE");
        enroll(student("s3"), a, "DROPPED");
        flushAndClear();

        SectionView v = catalog.sections(fall.getId(), null, null, null, null, null).items().get(0);

        assertThat(v.courseCode()).isEqualTo("T" + tag + "CS");
        assertThat(v.semester()).isEqualTo("Fall " + tag);
        assertThat(v.capacity()).isEqualTo(30);
        assertThat(v.enrolled()).isEqualTo(2);
        assertThat(v.status()).isEqualTo("ACTIVE");
        assertThat(v.teachers()).containsExactly(new TeacherRef(t.getId(), "Test Huseynova"));
    }

    @Test
    void sameSectionRoomOrBuildingTwiceIsRefused() {
        CourseSection a = section(cs, fall, "A", null);
        section(cs, fall, "B", null);
        flushAndClear();

        var again = new com.educationalproject.studentlms.dto.CourseSectionRequest();
        again.setCourseId(cs.getId());
        again.setSemesterId(fall.getId());
        again.setSectionCode("b");
        assertThatThrownBy(() -> academic.createCourseSection(again))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("already exists in Fall " + tag);
        again.setSemesterId(spring.getId());
        assertThat(academic.createCourseSection(again)).isNotNull();

        var rename = new com.educationalproject.studentlms.dto.UpdateSectionRequest();
        rename.setSectionCode("B");
        rename.setStatus("ACTIVE");
        rename.setVersion(a.getVersion());
        assertThatThrownBy(() -> academic.updateSection(a.getId(), rename))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("already exists");
        rename.setSectionCode("a"); // its own code, written differently
        academic.updateSection(a.getId(), rename);

        var room = new com.educationalproject.studentlms.dto.ClassroomRequest();
        room.setBuildingId(building.getId());
        room.setRoomNumber("r1");
        assertThatThrownBy(() -> academic.createClassroom(room))
                .isInstanceOf(IllegalStateException.class).hasMessage("Room r1 already exists in Bldg " + tag);
        room.setRoomNumber("R1");
        room.setVersion(em.find(Classroom.class, r2.getId()).getVersion());
        assertThatThrownBy(() -> academic.updateClassroom(r2.getId(), room)).isInstanceOf(IllegalStateException.class);

        var hall = new com.educationalproject.studentlms.dto.BuildingRequest();
        hall.setName("BLDG " + tag);
        assertThatThrownBy(() -> academic.createBuilding(hall))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("already exists");
    }

    @Test
    void newCreditsUpdateTheSavedGpa() {
        CourseSection a = section(cs, fall, "A", null);
        CourseSection b = section(ma, fall, "A", null);
        a.setGradesSubmittedAt(java.time.LocalDateTime.of(2027, 1, 20, 12, 0));
        b.setGradesSubmittedAt(java.time.LocalDateTime.of(2027, 1, 20, 12, 0));
        Student s = student("gpa");
        enroll(s, a, "ACTIVE");
        enroll(s, b, "ACTIVE");
        em.flush();
        em.createQuery("update Enrollment e set e.finalGrade = 95, e.letterGrade = 'A' where e.courseSection = :a")
                .setParameter("a", a).executeUpdate();
        em.createQuery("update Enrollment e set e.finalGrade = 75, e.letterGrade = 'C' where e.courseSection = :b")
                .setParameter("b", b).executeUpdate();
        em.createQuery("update Course c set c.credits = 3 where c in (:list)")
                .setParameter("list", List.of(cs, ma)).executeUpdate();
        em.clear();

        Course fresh = em.find(Course.class, cs.getId());
        var change = new com.educationalproject.studentlms.dto.CourseRequest();
        change.setDepartmentId(dept.getId());
        change.setCourseCode(fresh.getCourseCode());
        change.setCourseName(fresh.getCourseName());
        change.setCredits(9);
        change.setVersion(fresh.getVersion());
        academic.updateCourse(cs.getId(), change);
        flushAndClear();

        // (4 x 9 + 2 x 3) / 12
        assertThat(em.find(Student.class, s.getId()).getCurrentGpa()).isEqualByComparingTo("3.50");
    }

    @Test
    void searchTakesPercentAndUnderscoreLiterally() {
        assertThat(catalog.courses("T" + tag + "%", null, null).total()).isZero();
        assertThat(catalog.courses("T" + tag + "_S", null, null).total()).isZero();
        assertThat(catalog.courses("t" + tag + "cs", null, null).total()).isEqualTo(1);
        assertThat(catalog.users(null, "%", null, null).total()).isZero();
    }

    @Test
    void sectionFiltersAndOrder() {
        section(ma, fall, "B", null);
        section(cs, fall, "B", null);
        section(cs, fall, "A", null);
        section(cs, spring, "A", null);
        flushAndClear();

        assertThat(catalog.sections(fall.getId(), null, null, null, null, null).items())
                .extracting(s -> s.courseCode().substring(9) + "-" + s.sectionCode())
                .containsExactly("CS-A", "CS-B", "MA-B");
        assertThat(catalog.sections(fall.getId(), ma.getId(), null, null, null, null).items()).extracting(SectionView::sectionCode).containsExactly("B");
        assertThat(catalog.sections(spring.getId(), null, null, null, null, null).items()).hasSize(1);
        assertThat(catalog.sections(spring.getId(), null, null, null, null, null).items().get(0).enrolled()).isZero();
    }

    @Test
    void classroomsOfOneBuildingSortedByRoom() {
        flushAndClear();

        assertThat(catalog.classrooms(building.getId()))
                .extracting(ClassroomView::roomNumber).containsExactly("R1", "R2");
    }

    @Test
    void schedulesSortedByDayAndTimeWithFilters() {
        CourseSection a = section(cs, fall, "A", null);
        CourseSection b = section(ma, fall, "B", null);
        Teacher aliyev = teacher("Aliyev");
        assign(aliyev, a);
        schedule(a, r1, "WEDNESDAY", "09:00", "10:00");
        schedule(b, r2, "MONDAY", "13:00", "14:00");
        schedule(a, r1, "MONDAY", "09:00", "10:00");
        flushAndClear();

        List<ScheduleView> all = catalog.schedules(fall.getId(), null, null);
        assertThat(all).extracting(s -> s.dayOfWeek() + " " + s.startTime())
                .containsExactly("MONDAY 09:00", "MONDAY 13:00", "WEDNESDAY 09:00");
        assertThat(all.get(0).teachers()).containsExactly(new TeacherRef(aliyev.getId(), "Test Aliyev"));
        assertThat(all.get(0).roomNumber()).isEqualTo("R1");

        assertThat(catalog.schedules(null, b.getId(), null)).hasSize(1);
        assertThat(catalog.schedules(fall.getId(), null, r1.getId())).hasSize(2);
        assertThat(catalog.schedules(spring.getId(), null, null)).isEmpty();
    }

    @Test
    void referenceListsIncludeNewRows() {
        flushAndClear();

        assertThat(catalog.departments()).anySatisfy(d -> assertThat(d.code()).isEqualTo("D" + tag));
        assertThat(catalog.semesters()).anySatisfy(s -> {
            assertThat(s.name()).isEqualTo("Fall " + tag);
            assertThat(s.academicYear()).isEqualTo("T-" + tag);
        });
        assertThat(catalog.courses(tag, null, null).items()).anySatisfy(c -> assertThat(c.departmentCode()).isEqualTo("D" + tag));
        assertThat(catalog.buildings()).anySatisfy(b -> assertThat(b.name()).isEqualTo("Bldg " + tag));
    }

    // ---------- delete and drop, for real ----------

    @Test
    void emptySectionIsDeletedTogetherWithTeacherAssignment() {
        CourseSection a = section(cs, fall, "A", null);
        assign(teacher("Huseynova"), a);
        flushAndClear();

        academic.deleteSection(a.getId());
        flushAndClear();

        assertThat(em.find(CourseSection.class, a.getId())).isNull();
        assertThat(catalog.sections(fall.getId(), null, null, null, null, null).items()).isEmpty();
    }

    @Test
    void sectionWithStudentsAndClassesIsKept() {
        CourseSection a = section(cs, fall, "A", null);
        enroll(student("s1"), a, "ACTIVE");
        schedule(a, r1, "MONDAY", "09:00", "10:00");
        flushAndClear();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> academic.deleteSection(a.getId()))
                .hasMessage("Section A has enrollments, class schedules; it cannot be deleted. "
                        + "Set its status to CANCELLED instead");
        assertThat(em.find(CourseSection.class, a.getId())).isNotNull();
    }

    @Test
    void droppedStudentLeavesCountButKeepsRecord() {
        CourseSection a = section(cs, fall, "A", 2);
        enroll(student("s1"), a, "ACTIVE");
        enroll(student("s2"), a, "ACTIVE");
        flushAndClear();
        Integer first = academic.sectionEnrollments(a.getId(), null, null).items().get(0).id();

        academic.dropEnrollment(first);
        flushAndClear();

        assertThat(catalog.sections(fall.getId(), null, null, null, null, null).items().get(0).enrolled()).isEqualTo(1);
        assertThat(academic.sectionEnrollments(a.getId(), null, null).items())
                .extracting(e -> e.status()).containsExactly("DROPPED", "ACTIVE");
    }

    @Test
    void roomInUseAndBuildingWithRoomsAreKept() {
        schedule(section(cs, fall, "A", null), r1, "MONDAY", "09:00", "10:00");
        flushAndClear();

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> academic.deleteClassroom(r1.getId()))
                .isInstanceOf(IllegalStateException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> academic.deleteBuilding(building.getId()))
                .isInstanceOf(IllegalStateException.class);
        academic.deleteClassroom(r2.getId());
        flushAndClear();
        assertThat(catalog.classrooms(building.getId())).extracting(ClassroomView::roomNumber).containsExactly("R1");
    }

    // ---------- helpers ----------

    private <T> T persist(T entity, java.util.function.Consumer<T> setup) {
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
            c.setCredits(3);
        });
    }

    private Classroom room(String number) {
        return persist(new Classroom(), c -> { c.setBuilding(building); c.setRoomNumber(number); });
    }

    private CourseSection section(Course course, Semester semester, String code, Integer capacity) {
        return persist(new CourseSection(), s -> {
            s.setCourse(course);
            s.setSemester(semester);
            s.setSectionCode(code);
            s.setCapacity(capacity);
            s.setStatus("ACTIVE");
        });
    }

    private void schedule(CourseSection s, Classroom room, String day, String start, String end) {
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

    private void enroll(Student st, CourseSection s, String status) {
        persist(new Enrollment(), e -> { e.setStudent(st); e.setCourseSection(s); e.setStatus(status); });
    }
}
