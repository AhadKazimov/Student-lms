package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AdminViews.FailedPrerequisiteView;
import com.educationalproject.studentlms.dto.EnrollRequest;
import com.educationalproject.studentlms.dto.StudentViews.OpenSection;
import com.educationalproject.studentlms.dto.StudyPlanViews.AddItem;
import com.educationalproject.studentlms.dto.StudyPlanViews.PlanItem;
import com.educationalproject.studentlms.dto.StudyPlanViews.Progress;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.service.StudyPlanService.Suggestion;
import com.educationalproject.studentlms.util.EnrollmentLimitException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Study plans, what they say about a student, and the rules that go with them (credit limit, no repeating a course
 * passed well). Every course is 4 credits. Runs against the configured MySQL database in a transaction that is rolled back.
 */
@SpringBootTest
@Transactional
class StudyPlanDbTest {

    @Autowired StudyPlanService plans;
    @Autowired StudyPlanAdminService admin;
    @Autowired StudentCourseService courses;
    @Autowired StudentEnrollmentService enrollments;
    @Autowired WaitlistService waitlist;
    @Autowired AdminAcademicService academic;
    @Autowired PrerequisiteService prerequisites;
    @Autowired GraduationService graduation;
    @Autowired StudentStatusService statuses;
    @Autowired AdminCatalogService catalog;
    @Autowired com.educationalproject.studentlms.repository.EnrollmentRepository enrollmentRepository;
    @Autowired EntityManager em;

    DbFixture f;
    Student ali;
    Semester past;
    Integer program;

    @BeforeEach
    void fixtures() {
        f = new DbFixture(em);
        ali = f.student("Ali");
        ali.setAdmissionYear(2025);
        program = f.spec.getId();
        past = f.persist(new Semester(), s -> {
            s.setAcademicYear(f.year);
            s.setName("Past " + f.tag);
            s.setStartDate(LocalDate.of(2025, 9, 1));
            s.setEndDate(LocalDate.of(2026, 1, 15));
        });
    }

    private void graded(Course c, String grade, String letter) {
        CourseSection s = f.section(c, "P");
        s.setSemester(past);
        s.setStatus("CLOSED");
        s.setGradesSubmittedAt(LocalDateTime.of(2026, 1, 20, 12, 0));
        Enrollment e = f.enroll(ali, s, "ACTIVE");
        e.setFinalGrade(new BigDecimal(grade));
        e.setLetterGrade(letter);
    }

    private void fixed(int year, String season, Course c) {
        admin.addItem(program, new AddItem(year, season, c.getId(), null, null));
    }

    private Integer list(String name, Course... on) {
        Integer id = admin.addList(program, name);
        for (Course c : on) {
            admin.addToList(id, c.getId());
        }
        return id;
    }

    private void enroll(CourseSection s) {
        EnrollRequest r = new EnrollRequest();
        r.setCourseSectionId(s.getId());
        enrollments.enroll(ali.getUser().getEmail(), r);
    }

    private List<OpenSection> open(boolean joinable) {
        return courses.openSections(ali.getUser().getEmail(), f.fall.getId(), null, joinable, null, null).items();
    }

    /** Ali's row on the "ready to graduate" list, or null. */
    private com.educationalproject.studentlms.dto.AdminViews.GraduateView readyRow() {
        f.flushAndClear();
        return graduation.ready(0, 200).items().stream().filter(g -> g.studentId().equals(ali.getId())).findFirst().orElse(null);
    }

    @Test
    void readyToGraduateOnceEveryLineOfThePlanIsPassed() {
        Course fixed = f.course("A"), wide = f.course("B"), narrow = f.course("C"), outside = f.course("D");
        assertThat(readyRow()).as("no plan, nothing to finish").isNull();
        fixed(1, "FALL", fixed);
        Integer both = list("Both", wide, narrow);
        Integer one = list("One", wide);
        admin.addItem(program, new AddItem(1, "SPRING", null, both, 4));
        admin.addItem(program, new AddItem(2, "SPRING", null, one, 4));
        graded(wide, "80", "B");
        graded(outside, "95", "A");
        graded(fixed, "40", "F");
        graded(narrow, "70", "C");
        assertThat(readyRow()).as("a fixed course is failed").isNull();

        // Passed the second time. "wide" has to give up the first choice for "narrow".
        long before = catalog.dashboard(f.fall.getId()).readyToGraduateCount();
        graded(fixed, "65", "D");
        assertThat(readyRow()).satisfies(g -> {
            assertThat(g.credits()).isEqualTo(12);
            assertThat(g.unfinished()).isZero();
            assertThat(g.admissionYear()).isEqualTo(2025);
        });
        assertThat(catalog.dashboard(f.fall.getId()).readyToGraduateCount()).isEqualTo(before + 1);

        Enrollment extra = f.enroll(ali, f.section(f.course("E"), "A"), "ACTIVE");
        assertThat(readyRow().unfinished()).isEqualTo(1);
        em.find(Enrollment.class, extra.getId()).setStatus("DROPPED");
        f.flushAndClear();
        statuses.change(ali.getId(), "GRADUATED");
        assertThat(readyRow()).isNull();
    }

    @Test
    void enoughCoursesAreNotReadyWhenTheyDoNotFillTheChoices() {
        Course a = f.course("A"), outside = f.course("D");
        Integer one = list("One", a);
        admin.addItem(program, new AddItem(1, "FALL", null, one, 4));
        admin.addItem(program, new AddItem(1, "SPRING", null, one, 4));
        graded(a, "90", "A");
        graded(outside, "90", "A");
        assertThat(readyRow()).isNull();
    }

    @Test
    void showsWhereTheStudentStands() {
        Course passed = f.course("A"), failed = f.course("B"), taking = f.course("C"), todo = f.course("D");
        Course chosen = f.course("E"), option = f.course("F"), outside = f.course("G");
        fixed(1, "FALL", passed);
        fixed(1, "fall", failed);
        fixed(2, "FALL", taking);
        fixed(4, "SPRING", todo);
        Integer humanity = list("Humanity", chosen, option);
        admin.addItem(program, new AddItem(1, "SPRING", null, humanity, 3));
        admin.addItem(program, new AddItem(2, "SPRING", null, humanity, 3));
        graded(passed, "65", "D");
        graded(failed, "40", "F");
        graded(chosen, "90", "A");
        graded(outside, "85", "B");
        f.enroll(ali, f.section(taking, "A"), "ACTIVE");
        f.enroll(ali, f.section(todo, "A"), "DROPPED");
        f.flushAndClear();

        var plan = plans.ofStudent(ali.getUser().getEmail());

        assertThat(plan.totalCredits()).isEqualTo(4 * 4 + 2 * 3);
        assertThat(plan.earnedCredits()).isEqualTo(8);
        assertThat(plan.takingCredits()).isEqualTo(4);
        assertThat(plan.yearOfStudy()).isEqualTo(
                com.educationalproject.studentlms.util.StudyYear.on(LocalDate.now(), ali.getAdmissionYear()));
        assertThat(plan.terms()).extracting(t -> t.year() + " " + t.season())
                .containsExactly("1 FALL", "1 SPRING", "2 FALL", "2 SPRING", "4 SPRING");
        assertThat(plan.terms().stream().flatMap(t -> t.items().stream()))
                .extracting(PlanItem::listName, i -> i.course() == null ? null : i.course().courseCode(), PlanItem::status)
                .containsExactly(tuple(null, passed.getCourseCode(), Progress.PASSED),
                        tuple(null, failed.getCourseCode(), Progress.FAILED),
                        tuple("Humanity", chosen.getCourseCode(), Progress.PASSED),
                        tuple(null, taking.getCourseCode(), Progress.TAKING),
                        tuple("Humanity", null, Progress.TODO),
                        tuple(null, todo.getCourseCode(), Progress.TODO));
        assertThat(plan.others()).extracting(c -> c.courseCode()).containsExactly(outside.getCourseCode());
        // Staff see the same; the plan alone has nobody's progress.
        assertThat(plans.ofStudent(ali.getId())).isEqualTo(plan);
        assertThat(admin.plan(program).terms().get(0).items().get(0).status()).isNull();
    }

    @Test
    void enrollPageListsThePlannedCoursesFirst() {
        // Codes run against the expected order, so the order cannot come from them.
        Course other = f.course("A"), later = f.course("B"), elective = f.course("C"), failed = f.course("D");
        Course overdue = f.course("E"), now = f.course("F");
        fixed(2, "FALL", now);
        fixed(1, "SPRING", overdue);
        fixed(3, "FALL", later);
        fixed(1, "FALL", failed);
        admin.addItem(program, new AddItem(2, "SPRING", null, list("Humanity", elective), 3));
        graded(failed, "40", "F");
        for (Course c : List.of(other, later, elective, failed, overdue, now)) {
            f.section(c, "A");
        }
        f.flushAndClear();

        assertThat(open(false)).extracting(OpenSection::courseCode, OpenSection::suggestion, OpenSection::electiveList, OpenSection::lastGrade)
                .containsExactly(tuple(overdue.getCourseCode(), Suggestion.PLANNED, null, null),
                        tuple(now.getCourseCode(), Suggestion.PLANNED, null, null),
                        tuple(failed.getCourseCode(), Suggestion.REPEAT, null, "F"),
                        tuple(elective.getCourseCode(), Suggestion.ELECTIVE, "Humanity", null),
                        tuple(later.getCourseCode(), Suggestion.LATER, null, null),
                        tuple(other.getCourseCode(), Suggestion.OTHER, null, null));
        assertThat(open(true)).hasSize(6);
    }

    @Test
    void aCoursePassedWithCOrBetterCannotBeTakenAgain() {
        Course good = f.course("C"), poor = f.course("D"), failed = f.course("F");
        graded(good, "70", "C");
        graded(poor, "60", "D");
        graded(failed, "59", "F");
        CourseSection goodAgain = f.section(good, "A"), poorAgain = f.section(poor, "A"), failedAgain = f.section(failed, "A");
        f.flushAndClear();

        assertThat(open(true)).extracting(OpenSection::courseCode).containsExactly(failed.getCourseCode(), poor.getCourseCode());
        assertThat(open(false)).extracting(OpenSection::canRepeat).containsExactly(true, false, true);
        assertThatThrownBy(() -> enroll(goodAgain)).isInstanceOf(IllegalStateException.class)
                .hasMessage(good.getCourseCode() + " is already passed with grade C: only a course graded D or F can be taken again");
        enroll(poorAgain);
        enroll(failedAgain);

        // Staff are warned, and may go ahead.
        assertThatThrownBy(() -> enrollments.enrollByStaff(ali.getId(), goodAgain.getId(), false))
                .isInstanceOf(EnrollmentLimitException.class);
        assertThat(enrollments.enrollByStaff(ali.getId(), goodAgain.getId(), true).getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void creditsStayWithinTheSemestersLimit() {
        f.fall.setCreditLimit(8);
        CourseSection a = f.section(f.course("A"), "A"), b = f.section(f.course("B"), "A"), c = f.section(f.course("C"), "A");
        CourseSection cancelled = f.section(f.course("X"), "A");
        cancelled.setStatus("CANCELLED");
        f.enroll(ali, cancelled, "ACTIVE");
        CourseSection full = f.section(f.course("W"), "A");
        full.setCapacity(1);
        f.enroll(f.student("Other"), full, "ACTIVE");
        f.flushAndClear();

        enroll(a);
        // Two places in line while there is room for one more course; then the seat no longer fits.
        waitlist.join(ali.getUser().getEmail(), full.getId());
        enroll(b);
        f.flushAndClear();

        assertThat(courses.openSemesters(ali.getUser().getEmail())).filteredOn(s -> s.id().equals(f.fall.getId()))
                .extracting(s -> s.creditLimit(), s -> s.credits(), s -> s.yearOfStudy()).containsExactly(tuple(8, 8L, 2));
        assertThat(open(true)).isEmpty();
        assertThat(open(false)).filteredOn(OpenSection::overCreditLimit).extracting(OpenSection::courseSectionId)
                .containsExactlyInAnyOrder(c.getId(), full.getId());
        assertThatThrownBy(() -> enroll(c)).isInstanceOf(IllegalStateException.class)
                .hasMessage("This would make 12 credits in " + f.fall.getName() + "; the limit is 8");
        assertThatThrownBy(() -> enrollments.enrollByStaff(ali.getId(), c.getId(), false))
                .isInstanceOf(EnrollmentLimitException.class);

        em.find(CourseSection.class, full.getId()).setCapacity(2);
        em.flush();
        assertThat(waitlist.fillFreeSeats(full.getId())).isZero();

        enrollments.enrollByStaff(ali.getId(), c.getId(), true);
        em.flush();
        assertThat(em.createQuery("select count(e) from Enrollment e where e.student.id = :s and e.courseSection.id = :c", Long.class)
                .setParameter("s", ali.getId()).setParameter("c", c.getId()).getSingleResult()).isEqualTo(1);
    }

    @Test
    void prerequisitesMustBePassedOrBeingTakenEarlier() {
        Course passed = f.course("A"), failed = f.course("B"), now = f.course("C"), wanted = f.course("Z"), next = f.course("Y");
        graded(passed, "60", "D");
        graded(failed, "40", "F");
        prerequisites.add(wanted.getId(), passed.getId());
        prerequisites.add(wanted.getId(), failed.getId());
        prerequisites.add(next.getId(), now.getId());
        Semester spring = f.persist(new Semester(), s -> {
            s.setAcademicYear(f.year);
            s.setName("Next " + f.tag);
            s.setStartDate(f.fall.getStartDate().plusMonths(5));
            s.setEndDate(f.fall.getStartDate().plusMonths(9));
        });
        CourseSection wantedSection = f.section(wanted, "A"), sameTerm = f.section(next, "A"), nextTerm = f.section(next, "B");
        nextTerm.setSemester(spring);
        Enrollment taking = f.enroll(ali, f.section(now, "A"), "ACTIVE");
        f.flushAndClear();

        // Taken now counts for next semester, not for this one.
        String email = ali.getUser().getEmail();
        assertThat(open(true)).isEmpty();
        assertThat(courses.openSections(email, spring.getId(), null, true, null, null).items())
                .extracting(OpenSection::courseSectionId).containsExactly(nextTerm.getId());
        assertThat(open(false)).filteredOn(s -> s.courseSectionId().equals(wantedSection.getId())).singleElement()
                .satisfies(s -> assertThat(s.prerequisites()).extracting(p -> p.courseCode(), p -> p.met())
                        .containsExactly(tuple(passed.getCourseCode(), true), tuple(failed.getCourseCode(), false)));
        assertThatThrownBy(() -> enroll(wantedSection)).isInstanceOf(IllegalStateException.class)
                .hasMessage(wanted.getCourseCode() + " has prerequisites not passed yet: " + failed.getCourseCode());
        assertThatThrownBy(() -> enroll(sameTerm)).hasMessageContaining("not passed yet: " + now.getCourseCode());

        // A dropped course no longer counts.
        em.find(Enrollment.class, taking.getId()).setStatus("DROPPED");
        f.flushAndClear();
        assertThatThrownBy(() -> enroll(nextTerm)).hasMessageContaining("not passed yet: " + now.getCourseCode());
        assertThat(courses.openSections(email, spring.getId(), null, true, null, null).items()).isEmpty();
        em.find(Enrollment.class, taking.getId()).setStatus("ACTIVE");
        f.flushAndClear();
        enroll(nextTerm);

        // Staff are warned, and may go ahead.
        assertThatThrownBy(() -> enrollments.enrollByStaff(ali.getId(), wantedSection.getId(), false))
                .isInstanceOf(EnrollmentLimitException.class);
        assertThat(enrollments.enrollByStaff(ali.getId(), wantedSection.getId(), true).getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void aCourseOnTwoListsMakesRoomForAnother() {
        Course both = f.course("A"), onlyFirst = f.course("B");
        Integer first = list("First", both, onlyFirst), second = list("Second", both);
        admin.addItem(program, new AddItem(1, "FALL", null, first, 4));
        admin.addItem(program, new AddItem(1, "SPRING", null, second, 4));
        graded(both, "90", "A");
        graded(onlyFirst, "90", "A");
        f.flushAndClear();

        var plan = plans.ofStudent(ali.getId());

        assertThat(plan.earnedCredits()).isEqualTo(8);
        assertThat(plan.others()).isEmpty();
    }

    @Test
    void reinstatingWarnsLikeEnrolling() {
        Course needed = f.course("A"), wanted = f.course("B");
        prerequisites.add(wanted.getId(), needed.getId());
        graded(needed, "40", "F");
        Enrollment left = f.enroll(ali, f.section(wanted, "A"), "DROPPED");
        f.flushAndClear();

        assertThatThrownBy(() -> academic.reinstateEnrollment(left.getId(), false)).isInstanceOf(EnrollmentLimitException.class)
                .hasMessage(wanted.getCourseCode() + " has prerequisites not passed yet: " + needed.getCourseCode());
        academic.reinstateEnrollment(left.getId(), true);
        f.flushAndClear();

        Enrollment back = em.find(Enrollment.class, left.getId());
        assertThat(back.getStatus()).isEqualTo("ACTIVE");
        assertThat(back.isPrerequisitesWaived()).isTrue();
    }

    @Test
    void waitlistKeepsToPrerequisites() {
        Course needed = f.course("A"), wanted = f.course("B");
        prerequisites.add(wanted.getId(), needed.getId());
        CourseSection full = f.section(wanted, "A");
        full.setCapacity(1);
        f.enroll(f.student("Other"), full, "ACTIVE");
        f.flushAndClear();
        String email = ali.getUser().getEmail();
        assertThatThrownBy(() -> waitlist.join(email, full.getId())).hasMessageContaining("not passed yet");

        // Asked for while they were in line: the seat goes to nobody.
        prerequisites.remove(wanted.getId(), needed.getId());
        f.flushAndClear();
        waitlist.join(email, full.getId());
        prerequisites.add(wanted.getId(), needed.getId());
        em.find(CourseSection.class, full.getId()).setCapacity(2);
        f.flushAndClear();
        assertThat(waitlist.fillFreeSeats(full.getId())).isZero();
    }

    @Test
    void listsStudentsWhoFailedAPrerequisiteAfterEnrolling() {
        Course first = f.course("A"), second = f.course("B");
        prerequisites.add(second.getId(), first.getId());
        CourseSection firstNow = f.section(first, "A"), next = f.section(second, "B");
        Semester spring = f.persist(new Semester(), s -> {
            s.setAcademicYear(f.year);
            s.setName("Next " + f.tag);
            s.setStartDate(f.fall.getStartDate().plusMonths(5));
            s.setEndDate(f.fall.getStartDate().plusMonths(9));
        });
        next.setSemester(spring);
        Student passes = f.student("Passes"), leaves = f.student("Leaves"), never = f.student("Never"), allowed = f.student("Allowed");
        Enrollment fails = f.enroll(ali, firstNow, "ACTIVE"), good = f.enroll(passes, firstNow, "ACTIVE");
        Enrollment left = f.enroll(leaves, firstNow, "ACTIVE"), other = f.enroll(allowed, firstNow, "DROPPED");
        f.flushAndClear();
        enroll(next);
        f.enroll(passes, next, "ACTIVE");
        f.enroll(leaves, next, "ACTIVE");
        // In the course from before it had a prerequisite: not on the list.
        f.enroll(never, next, "ACTIVE");
        // Staff knew when they enrolled this one.
        enrollments.enrollByStaff(allowed.getId(), next.getId(), true);
        f.flushAndClear();
        assertThat(failedIn(next)).isEmpty();
        long before = enrollmentRepository.countFailedPrerequisites();

        em.find(Enrollment.class, left.getId()).setStatus("DROPPED");
        em.find(CourseSection.class, firstNow.getId()).setGradesSubmittedAt(LocalDateTime.of(2027, 1, 20, 12, 0));
        grade(fails, "40", "F");
        grade(good, "60", "D");
        f.flushAndClear();

        var failed = failedIn(next);
        assertThat(failed).extracting(v -> v.studentId(), v -> v.missing().get(0).courseCode(), v -> v.missing().get(0).letterGrade())
                .containsExactlyInAnyOrder(tuple(ali.getId(), first.getCourseCode(), "F"), tuple(leaves.getId(), first.getCourseCode(), null));
        assertThat(enrollmentRepository.countFailedPrerequisites()).isEqualTo(before + 2);

        // One may stay, the other is dropped: the list is done.
        Integer alis = failed.stream().filter(v -> v.studentId().equals(ali.getId())).findFirst().orElseThrow().enrollmentId();
        Integer leavers = failed.stream().filter(v -> v.studentId().equals(leaves.getId())).findFirst().orElseThrow().enrollmentId();
        prerequisites.waive(alis);
        academic.dropEnrollment(leavers);
        f.flushAndClear();
        assertThat(failedIn(next)).isEmpty();
        assertThat(em.find(Enrollment.class, alis).getStatus()).isEqualTo("ACTIVE");
        assertThatThrownBy(() -> prerequisites.waive(leavers)).hasMessage("This student is no longer in the course");
    }

    private void grade(Enrollment e, String grade, String letter) {
        Enrollment now = em.find(Enrollment.class, e.getId());
        now.setFinalGrade(new BigDecimal(grade));
        now.setLetterGrade(letter);
    }

    private List<FailedPrerequisiteView> failedIn(CourseSection section) {
        return prerequisites.failed(0, 200).items().stream().filter(v -> v.courseSectionId().equals(section.getId())).toList();
    }

    @Test
    void refusesMistakesInPrerequisites() {
        Course a = f.course("A"), b = f.course("B"), c = f.course("C");
        Integer version = em.find(Course.class, b.getId()).getVersion();
        prerequisites.add(b.getId(), a.getId());
        prerequisites.add(c.getId(), b.getId());
        f.flushAndClear();

        assertThatThrownBy(() -> prerequisites.add(a.getId(), a.getId())).hasMessage("A course cannot be its own prerequisite");
        assertThatThrownBy(() -> prerequisites.add(b.getId(), a.getId()))
                .hasMessage(a.getCourseCode() + " is already a prerequisite of " + b.getCourseCode());
        assertThatThrownBy(() -> prerequisites.add(a.getId(), c.getId()))
                .hasMessage(c.getCourseCode() + " cannot be a prerequisite of " + a.getCourseCode() + ": it requires that course itself");
        assertThatThrownBy(() -> academic.deleteCourse(a.getId()))
                .hasMessage("Course " + a.getCourseCode() + " is a prerequisite of " + b.getCourseCode() + "; remove it there first");
        // An edit form opened before the change can still be saved.
        assertThat(em.find(Course.class, b.getId()).getVersion()).isEqualTo(version);
        assertThat(prerequisites.of(c.getId())).extracting(p -> p.courseCode()).containsExactly(b.getCourseCode());

        prerequisites.remove(b.getId(), a.getId());
        em.flush();
        academic.deleteCourse(a.getId());
        // Deleting a course takes its own prerequisites with it.
        academic.deleteCourse(c.getId());
        em.flush();
        assertThat(prerequisites.of(b.getId())).isEmpty();
    }

    @Test
    void refusesMistakesInAPlan() {
        Course a = f.course("A");
        fixed(1, "FALL", a);
        Integer list = list("Humanity", a);
        admin.addItem(program, new AddItem(1, "FALL", null, list, 3));
        f.flushAndClear();

        assertThatThrownBy(() -> fixed(2, "FALL", a)).hasMessage(a.getCourseCode() + " is already in this study plan");
        assertThatThrownBy(() -> admin.addItem(program, new AddItem(1, "FALL", null, null, 3)))
                .hasMessage("Choose a course or an elective list");
        assertThatThrownBy(() -> admin.addItem(program, new AddItem(1, "WINTER", a.getId(), null, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("season must be one of");
        assertThatThrownBy(() -> admin.addList(program, "humanity")).hasMessageContaining("already exists");
        assertThatThrownBy(() -> admin.addToList(list, a.getId())).hasMessage(a.getCourseCode() + " is already on the list Humanity");
        assertThatThrownBy(() -> admin.removeList(list)).hasMessageContaining("take it out of the plan first");
        assertThatThrownBy(() -> academic.deleteCourse(a.getId())).hasMessageContaining("is in a study plan");

        // Taken apart again, nothing holds the course.
        admin.plan(program).terms().forEach(t -> t.items().forEach(i -> admin.removeItem(i.id())));
        admin.removeFromList(list, a.getId());
        em.flush();
        admin.removeList(list);
        academic.deleteCourse(a.getId());
        em.flush();
        assertThat(admin.plan(program).totalCredits()).isZero();
    }
}
