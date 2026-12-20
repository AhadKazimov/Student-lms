package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AcademicYearRequest;
import com.educationalproject.studentlms.dto.AdminViews.UserView;
import com.educationalproject.studentlms.dto.SemesterRequest;
import com.educationalproject.studentlms.entity.AcademicYear;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Department;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Specialization;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Academic years, semesters and the user list, against the configured MySQL database with fresh test data.
 * Every test runs in a transaction that is rolled back, so nothing is saved.
 */
@SpringBootTest
@Transactional
class AdminTermDbTest {

    @Autowired AdminTermService terms;
    @Autowired AdminCatalogService catalog;
    @Autowired EntityManager em;

    private String tag;
    private AcademicYear year;

    @BeforeEach
    void fixtures() {
        tag = UUID.randomUUID().toString().substring(0, 8);
        year = terms.createAcademicYear(yearRequest("Y" + tag, "2030-09-01", "2031-08-31"));
    }

    @Nested
    class AcademicYears {

        @Test
        void listedWithTheirSemesterCount() {
            terms.createSemester(semester("Fall", "2030-09-01", "2031-01-15"));
            flushAndClear();

            assertThat(catalog.academicYears()).anySatisfy(y -> {
                assertThat(y.name()).isEqualTo("Y" + tag);
                assertThat(y.startDate()).isEqualTo(LocalDate.of(2030, 9, 1));
                assertThat(y.semesters()).isEqualTo(1);
            });
        }

        @Test
        void nameMustBeUnique() {
            assertThatThrownBy(() -> terms.createAcademicYear(yearRequest("y" + tag, "2032-09-01", "2033-08-31")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("An academic year named Y" + tag + " already exists");
        }

        @Test
        void endMustBeAfterStartAndDatesAreRequired() {
            assertThatThrownBy(() -> terms.createAcademicYear(yearRequest("Z" + tag, "2032-09-01", "2032-09-01")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("endDate must be after startDate");
            assertThatThrownBy(() -> terms.createAcademicYear(yearRequest("Z" + tag, "2032-09-01", null)))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("endDate is required");
            assertThatThrownBy(() -> terms.createAcademicYear(yearRequest("Z" + tag, "1 Sept", "2033-01-01")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith("startDate must be a date");
        }

        @Test
        void renamingKeepsItsOwnNameAndDatesCanOnlyShrinkAroundSemesters() {
            terms.createSemester(semester("Fall", "2030-09-01", "2031-01-15"));

            AcademicYear same = terms.updateAcademicYear(year.getId(), edit(yearRequest("Y" + tag, "2030-08-25", "2031-08-31")));
            assertThat(same.getStartDate()).isEqualTo(LocalDate.of(2030, 8, 25));

            assertThatThrownBy(() -> terms.updateAcademicYear(year.getId(), edit(yearRequest("Y" + tag, "2030-10-01", "2031-08-31"))))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Semester Fall (2030-09-01 to 2031-01-15) would no longer fit inside the year");
        }
    }

    @Nested
    class Semesters {

        @Test
        void createdAndListedWithTheirYear() {
            Semester fall = terms.createSemester(semester("  Fall  ", "2030-09-01", "2031-01-15"));
            flushAndClear();

            assertThat(catalog.semesters()).anySatisfy(s -> {
                assertThat(s.id()).isEqualTo(fall.getId());
                assertThat(s.name()).isEqualTo("Fall");
                assertThat(s.academicYear()).isEqualTo("Y" + tag);
                assertThat(s.academicYearId()).isEqualTo(year.getId());
                assertThat(s.endDate()).isEqualTo(LocalDate.of(2031, 1, 15));
            });
        }

        @Test
        void ownLastDayToDropInsideTheSemesterElseTheDefault() {
            SemesterRequest withDeadline = semester("Fall", "2030-09-01", "2031-01-15");
            withDeadline.setDropDeadline("2030-09-30");
            Semester fall = terms.createSemester(withDeadline);
            Semester spring = terms.createSemester(semester("Spring", "2031-02-01", "2031-05-31"));
            flushAndClear();

            assertThat(catalog.semesters()).anySatisfy(s -> {
                assertThat(s.id()).isEqualTo(fall.getId());
                assertThat(s.dropDeadline()).isEqualTo(LocalDate.of(2030, 9, 30));
                assertThat(s.dropUntil()).isEqualTo(LocalDate.of(2030, 9, 30));
            });
            assertThat(catalog.semesters()).anySatisfy(s -> {
                assertThat(s.id()).isEqualTo(spring.getId());
                assertThat(s.dropDeadline()).isNull();
                assertThat(s.dropUntil()).isEqualTo(LocalDate.of(2031, 2, 15));
            });

            SemesterRequest outside = semester("Summer", "2031-06-01", "2031-07-31");
            outside.setDropDeadline("2031-08-01");
            assertThatThrownBy(() -> terms.createSemester(outside))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("dropDeadline must be between startDate and endDate");
            outside.setDropDeadline("soon");
            assertThatThrownBy(() -> terms.createSemester(outside))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith("dropDeadline must be a date");
        }

        @Test
        void mustLieInsideTheYear() {
            assertThatThrownBy(() -> terms.createSemester(semester("Fall", "2030-08-31", "2031-01-15")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("The semester must lie inside Y" + tag + " (2030-09-01 to 2031-08-31)");
        }

        @Test
        void mayNotOverlapAnotherSemesterOfTheYear() {
            terms.createSemester(semester("Fall", "2030-09-01", "2031-01-15"));

            assertThatThrownBy(() -> terms.createSemester(semester("Spring", "2031-01-15", "2031-05-31")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("The dates overlap Fall (2030-09-01 to 2031-01-15)");
            assertThat(terms.createSemester(semester("Spring", "2031-01-16", "2031-05-31")).getId()).isNotNull();
        }

        @Test
        void nameIsUniqueWithinTheYear() {
            terms.createSemester(semester("Fall", "2030-09-01", "2031-01-15"));

            assertThatThrownBy(() -> terms.createSemester(semester("FALL", "2031-02-01", "2031-05-31")))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Y" + tag + " already has a semester named Fall");
        }

        @Test
        void editingMayKeepItsOwnDatesAndName() {
            Semester fall = terms.createSemester(semester("Fall", "2030-09-01", "2031-01-15"));

            SemesterRequest change = semester("Fall", "2030-09-02", "2031-01-15");
            change.setVersion(DbFixture.versionOf(em, Semester.class, fall.getId()));
            Semester edited = terms.updateSemester(fall.getId(), change);

            assertThat(edited.getStartDate()).isEqualTo(LocalDate.of(2030, 9, 2));
        }

        @Test
        void unknownYearOrSemesterIsBadRequest() {
            SemesterRequest r = semester("Fall", "2030-09-01", "2031-01-15");
            r.setAcademicYearId(-1);
            assertThatThrownBy(() -> terms.createSemester(r))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("Academic year not found: -1");
            assertThatThrownBy(() -> terms.deleteSemester(-1))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("Semester not found: -1");
        }

        @Test
        void deletedOnlyWhileItHasNoSections() {
            Semester fall = terms.createSemester(semester("Fall", "2030-09-01", "2031-01-15"));
            Semester spring = terms.createSemester(semester("Spring", "2031-02-01", "2031-05-31"));
            Department dept = persist(new Department(), d -> { d.setName("Dept " + tag); d.setCode("D" + tag); });
            Course course = persist(new Course(), c -> {
                c.setDepartment(dept); c.setCourseCode("T" + tag); c.setCourseName("Course"); c.setCredits(3);
            });
            persist(new CourseSection(), s -> {
                s.setCourse(course); s.setSemester(fall); s.setSectionCode("A"); s.setStatus("ACTIVE");
            });
            flushAndClear();

            assertThatThrownBy(() -> terms.deleteSemester(fall.getId()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Semester Fall has course sections; delete or move them first");

            terms.deleteSemester(spring.getId());
            flushAndClear();
            assertThat(em.find(Semester.class, spring.getId())).isNull();
        }
    }

    @Nested
    class Users {

        @Test
        void searchByRoleAndTextWithStudentAndTeacherIds() {
            Department dept = persist(new Department(), d -> { d.setName("Dept " + tag); d.setCode("D" + tag); });
            Specialization spec = persist(new Specialization(), s -> { s.setName("Spec " + tag); s.setDepartment(dept); });
            User su = user("Mammadova" + tag, User.Role.STUDENT, "N-" + tag);
            Student st = persist(new Student(), s -> { s.setUser(su); s.setSpecialization(spec); s.setStatus("ACTIVE"); });
            User tu = user("Aliyev" + tag, User.Role.TEACHER, null);
            tu.setIsActive(false);
            Teacher t = persist(new Teacher(), x -> { x.setUser(tu); x.setDepartment(dept); });
            flushAndClear();

            List<UserView> found = catalog.users(null, tag, null, null).items();
            assertThat(found).extracting(UserView::lastName).containsExactly("Aliyev" + tag, "Mammadova" + tag);

            UserView teacher = found.get(0);
            assertThat(teacher.role()).isEqualTo("TEACHER");
            assertThat(teacher.active()).isFalse();
            assertThat(teacher.teacherId()).isEqualTo(t.getId());
            assertThat(teacher.studentId()).isNull();

            UserView student = found.get(1);
            assertThat(student.active()).isTrue();
            assertThat(student.studentId()).isEqualTo(st.getId());
            assertThat(student.universityNumber()).isEqualTo("N-" + tag);

            assertThat(catalog.users("student", tag, null, null).items()).extracting(UserView::id).containsExactly(su.getId());
            assertThat(catalog.users(null, "n-" + tag.toUpperCase(), null, null).items()).extracting(UserView::id).containsExactly(su.getId());
            assertThat(catalog.users(null, "aliyev" + tag + "@TEST", null, null).items()).extracting(UserView::id).containsExactly(tu.getId());
        }

        @Test
        void unknownRoleIsBadRequest() {
            assertThatThrownBy(() -> catalog.users("janitor", null, null, null).items())
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("role must be one of ADMIN, REGISTRAR, TEACHER, STUDENT");
        }
    }

    /** An edit sends the year's version as it is now, like the screen that just read it. */
    private AcademicYearRequest edit(AcademicYearRequest r) {
        r.setVersion(DbFixture.versionOf(em, AcademicYear.class, year.getId()));
        return r;
    }

    private AcademicYearRequest yearRequest(String name, String start, String end) {
        AcademicYearRequest r = new AcademicYearRequest();
        r.setName(name);
        r.setStartDate(start);
        r.setEndDate(end);
        return r;
    }

    private SemesterRequest semester(String name, String start, String end) {
        SemesterRequest r = new SemesterRequest();
        r.setAcademicYearId(year.getId());
        r.setName(name);
        r.setStartDate(start);
        r.setEndDate(end);
        return r;
    }

    private User user(String lastName, User.Role role, String number) {
        return persist(new User(), u -> {
            u.setFirstName("Test");
            u.setLastName(lastName);
            u.setEmail(lastName.toLowerCase() + "@test.invalid");
            u.setPasswordHash("x");
            u.setRole(role);
            u.setUniversityNumber(number);
        });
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
}
