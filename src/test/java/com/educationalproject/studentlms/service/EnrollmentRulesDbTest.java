package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.EnrollRequest;
import com.educationalproject.studentlms.entity.ClassSchedule;
import com.educationalproject.studentlms.entity.Classroom;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Within one semester a student is in one section per course and never in two classes at once: when they enroll,
 * and when an admin reinstates them. Runs against the configured MySQL database in a transaction that is rolled back.
 */
@SpringBootTest
@Transactional
class EnrollmentRulesDbTest {

    @Autowired StudentEnrollmentService enrollments;
    @Autowired AdminAcademicService admin;
    @Autowired StudentCourseService courses;
    @Autowired EntityManager em;

    DbFixture f;
    Student ali;
    Classroom room;
    Course calculus;
    CourseSection calculusA;
    CourseSection calculusB;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        ali = f.student("Ali");
        room = f.room("R1");
        calculus = f.course("MATH");
        calculusA = f.section(calculus, "A");
        calculusB = f.section(calculus, "B");
        at(calculusA, "MONDAY", 9, 0, 10, 30);
        at(calculusB, "TUESDAY", 9, 0, 10, 30);
        f.enroll(ali, calculusA, "ACTIVE");
        f.flushAndClear();
    }

    private ClassSchedule at(CourseSection s, String day, int h1, int m1, int h2, int m2) {
        ClassSchedule c = f.schedule(s, room, day);
        c.setStartTime(LocalTime.of(h1, m1));
        c.setEndTime(LocalTime.of(h2, m2));
        return c;
    }

    private void enroll(CourseSection s) {
        EnrollRequest r = new EnrollRequest();
        r.setCourseSectionId(s.getId());
        enrollments.enroll(ali.getUser().getEmail(), r);
    }

    private long activeIn(CourseSection s) {
        return em.createQuery("select count(e) from Enrollment e where e.student.id = :st and e.courseSection.id = :s"
                        + " and e.status = 'ACTIVE'", Long.class)
                .setParameter("st", ali.getId()).setParameter("s", s.getId()).getSingleResult();
    }

    @Test
    void oneSectionOfACoursePerSemester() {
        assertThatThrownBy(() -> enroll(calculusB))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Already enrolled in " + calculus.getCourseCode()
                        + " section A this semester: only one section of a course at a time");
        assertThat(activeIn(calculusB)).isZero();
    }

    @Test
    void theSameCourseCanBeTakenAgainInAnotherSemester() {
        Semester spring = f.persist(new Semester(), s -> {
            s.setAcademicYear(f.year);
            s.setName("Spring " + calculus.getCourseCode());
            s.setStartDate(LocalDate.of(2027, 2, 1));
            s.setEndDate(LocalDate.of(2027, 6, 15));
        });
        CourseSection later = f.section(calculus, "S");
        later.setSemester(spring);
        // Same day and time as this term's class: other terms never meet.
        at(later, "MONDAY", 9, 0, 10, 30);
        f.flushAndClear();

        enroll(later);
        assertThat(activeIn(later)).isEqualTo(1);
    }

    @Test
    void refusesAClassAtTheSameTime() {
        CourseSection physics = f.section(f.course("PHYS"), "A");
        at(physics, "WEDNESDAY", 13, 0, 14, 30);
        at(physics, "MONDAY", 10, 0, 11, 30);
        f.flushAndClear();

        assertThatThrownBy(() -> enroll(physics))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Clashes with the class of " + calculus.getCourseCode() + " section A on MONDAY 09:00-10:30");
        assertThat(activeIn(physics)).isZero();
    }

    @Test
    void backToBackClassesAreFine() {
        CourseSection physics = f.section(f.course("PHYS"), "A");
        at(physics, "MONDAY", 10, 30, 12, 0);
        f.flushAndClear();

        enroll(physics);
        assertThat(activeIn(physics)).isEqualTo(1);
    }

    @Test
    void droppedCoursesAndCancelledSectionsDoNotCount() {
        CourseSection chemistry = f.section(f.course("CHEM"), "A");
        at(chemistry, "THURSDAY", 9, 0, 10, 30);
        f.enroll(ali, chemistry, "DROPPED");
        CourseSection biology = f.section(f.course("BIO"), "A");
        biology.setStatus("CANCELLED");
        at(biology, "FRIDAY", 9, 0, 10, 30);
        f.enroll(ali, biology, "ACTIVE");
        CourseSection physics = f.section(f.course("PHYS"), "A");
        at(physics, "THURSDAY", 9, 0, 10, 30);
        at(physics, "FRIDAY", 9, 0, 10, 30);
        f.flushAndClear();

        enroll(physics);
        assertThat(activeIn(physics)).isEqualTo(1);
    }

    @Test
    void aCancelledSectionFreesItsRoomAndComesBackOnlyWhileItIsFree() {
        DbFixture.loginAs(f.user("Admin", User.Role.ADMIN));
        CourseSection physics = f.section(f.course("PHYS"), "A");
        f.flushAndClear();
        var time = new com.educationalproject.studentlms.dto.ClassScheduleRequest();
        time.setCourseSectionId(physics.getId());
        time.setClassroomId(room.getId());
        time.setDayOfWeek("MONDAY");
        time.setStartTime("09:00");
        time.setEndTime("10:30");
        assertThatThrownBy(() -> admin.createClassSchedule(time)).hasMessageContaining("is already booked on MONDAY");

        setStatus(calculusA, "CANCELLED");
        Integer booked = admin.createClassSchedule(time);
        assertThatThrownBy(() -> setStatus(calculusA, "ACTIVE")).hasMessageContaining("is already booked on MONDAY");
        em.clear();

        admin.deleteClassSchedule(booked);
        setStatus(calculusA, "ACTIVE");
        assertThat(em.find(CourseSection.class, calculusA.getId()).getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void anAdminIsToldBeforeStudentsGetTwoClassesAtOnce() {
        DbFixture.loginAs(f.user("Admin", User.Role.ADMIN));
        Classroom other = f.room("R2");
        CourseSection physics = f.section(f.course("PHYS"), "A");
        ClassSchedule wednesday = at(physics, "WEDNESDAY", 9, 0, 10, 30);
        f.enroll(ali, physics, "ACTIVE");
        Student gone = f.student("Gone");
        f.enroll(gone, physics, "ACTIVE");
        f.enroll(gone, calculusA, "DROPPED");
        f.flushAndClear();

        // Ali has calculus on Monday 09:00-10:30. Right after it is fine, during it is a question.
        move(wednesday, other, "MONDAY", "10:30", "12:00", false);
        assertThatThrownBy(() -> move(wednesday, other, "MONDAY", "10:00", "11:30", false))
                .isInstanceOf(com.educationalproject.studentlms.util.StudentClashException.class)
                .hasMessage("Enrolled students who would have two classes at the same time: 1");
        em.clear();
        assertThat(em.find(ClassSchedule.class, wednesday.getId()).getStartTime()).isEqualTo(LocalTime.of(10, 30));
        move(wednesday, other, "MONDAY", "10:00", "11:30", true);
        // Only the room changes: nothing new for the students, so no question.
        Classroom third = f.room("R3");
        move(wednesday, third, "MONDAY", "10:00", "11:30", false);

        // A second class time asks the same way.
        var extra = new com.educationalproject.studentlms.dto.ClassScheduleRequest();
        extra.setCourseSectionId(physics.getId());
        extra.setClassroomId(other.getId());
        extra.setDayOfWeek("MONDAY");
        extra.setStartTime("09:00");
        extra.setEndTime("09:30");
        assertThatThrownBy(() -> admin.createClassSchedule(extra)).hasMessageEndingWith("same time: 1");

        // So does bringing the section back after cancelling it.
        setStatus(physics, "CANCELLED", false);
        assertThatThrownBy(() -> setStatus(physics, "ACTIVE", false)).hasMessageEndingWith("same time: 1");
        em.clear();
        setStatus(physics, "ACTIVE", true);
        assertThat(em.find(CourseSection.class, physics.getId()).getStatus()).isEqualTo("ACTIVE");
    }

    private void move(ClassSchedule c, Classroom to, String day, String start, String end, boolean anyway) {
        f.flushAndClear();
        var r = new com.educationalproject.studentlms.dto.ClassScheduleRequest();
        r.setClassroomId(to.getId());
        r.setDayOfWeek(day);
        r.setStartTime(start);
        r.setEndTime(end);
        r.setVersion(em.find(ClassSchedule.class, c.getId()).getVersion());
        r.setAllowStudentClashes(anyway);
        admin.updateClassSchedule(c.getId(), r);
        f.flushAndClear();
    }

    private void setStatus(CourseSection section, String status) {
        setStatus(section, status, false);
    }

    private void setStatus(CourseSection section, String status, boolean anyway) {
        f.flushAndClear();
        CourseSection now = em.find(CourseSection.class, section.getId());
        var r = new com.educationalproject.studentlms.dto.UpdateSectionRequest();
        r.setSectionCode(now.getSectionCode());
        r.setCapacity(now.getCapacity());
        r.setStatus(status);
        r.setAllowStudentClashes(anyway);
        r.setVersion(now.getVersion());
        admin.updateSection(section.getId(), r);
        f.flushAndClear();
    }

    @Test
    void reinstatingFollowsTheSameRules() {
        // Ali dropped section A and moved to B; putting A back would give him both.
        Enrollment a = em.createQuery("select e from Enrollment e where e.student.id = :st and e.courseSection.id = :s",
                        Enrollment.class)
                .setParameter("st", ali.getId()).setParameter("s", calculusA.getId()).getSingleResult();
        a.setStatus("DROPPED");
        f.enroll(em.find(Student.class, ali.getId()), em.find(CourseSection.class, calculusB.getId()), "ACTIVE");
        f.flushAndClear();
        DbFixture.loginAs(f.user("Admin", User.Role.ADMIN));

        assertThatThrownBy(() -> admin.reinstateEnrollment(a.getId(), false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("Already enrolled in " + calculus.getCourseCode() + " section B");
        assertThat(activeIn(calculusA)).isZero();
    }

    @Test
    void staffEnrollAStudentUnderTheSameRules() {
        CourseSection physics = f.section(f.course("PHYS"), "A");
        physics.setCapacity(1);
        CourseSection closed = f.section(f.course("CHEM"), "A");
        closed.setStatus("CLOSED");
        Student other = f.student("Other");
        f.flushAndClear();
        DbFixture.loginAs(f.user("Registrar", User.Role.REGISTRAR));

        enrollments.enrollByStaff(ali.getId(), physics.getId(), false);
        assertThat(activeIn(physics)).isEqualTo(1);
        assertThat(em.createQuery("select count(a) from AuditEntry a where a.action = 'ENROLLED_BY_STAFF'"
                        + " and a.courseSectionId = :s and a.subjectUserId = :st", Long.class)
                .setParameter("s", physics.getId()).setParameter("st", ali.getUser().getId()).getSingleResult()).isEqualTo(1);
        assertThat(courses.enrollmentsOf(ali.getId())).extracting(e -> e.courseSectionId())
                .containsExactlyInAnyOrder(calculusA.getId(), physics.getId());

        assertThatThrownBy(() -> enrollments.enrollByStaff(ali.getId(), physics.getId(), false))
                .hasMessage("Already enrolled in this course section");
        assertThatThrownBy(() -> enrollments.enrollByStaff(other.getId(), physics.getId(), false))
                .hasMessage("This course section is full");
        assertThatThrownBy(() -> enrollments.enrollByStaff(ali.getId(), closed.getId(), false))
                .hasMessage("This course section is not open for enrollment");
        assertThatThrownBy(() -> enrollments.enrollByStaff(ali.getId(), calculusB.getId(), false))
                .hasMessageStartingWith("Already enrolled in " + calculus.getCourseCode() + " section A");
    }

    @Test
    void staffCannotEnrollADeactivatedOrDroppedStudent() {
        Student gone = f.student("Gone");
        gone.getUser().setIsActive(false);
        Student dropped = f.student("Dropped");
        f.enroll(dropped, calculusB, "DROPPED");
        f.flushAndClear();
        DbFixture.loginAs(f.user("Admin", User.Role.ADMIN));

        assertThatThrownBy(() -> enrollments.enrollByStaff(gone.getId(), calculusB.getId(), false))
                .hasMessage("This account is deactivated");
        assertThatThrownBy(() -> enrollments.enrollByStaff(dropped.getId(), calculusB.getId(), false))
                .hasMessageStartingWith("This student was in this section before");
        assertThatThrownBy(() -> enrollments.enrollByStaff(null, calculusB.getId(), false))
                .hasMessage("studentId is required");
    }
}
