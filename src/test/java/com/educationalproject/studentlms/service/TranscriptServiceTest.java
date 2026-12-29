package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.CourseGradeDetail;
import com.educationalproject.studentlms.dto.TranscriptResponse;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TranscriptServiceTest {

    private static final String EMAIL = "student@uni.edu";

    @Mock EnrollmentRepository enrollmentRepository;
    @Mock StudentRepository studentRepository;
    @Mock UserRepository userRepository;
    @Mock com.educationalproject.studentlms.repository.ExamRetakeRepository examRetakeRepository;

    @InjectMocks TranscriptService service;

    private Student student;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1);
        student = new Student();
        student.setId(20);
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(studentRepository.findByUserId(1)).thenReturn(Optional.of(student));
        lenient().when(studentRepository.findById(20)).thenReturn(Optional.of(student));
    }

    @Test
    void saysWhoseItIsForThePrintedCopy() {
        var department = new com.educationalproject.studentlms.entity.Department();
        department.setName("Engineering");
        var program = new com.educationalproject.studentlms.entity.Specialization();
        program.setName("Computer Science");
        program.setDepartment(department);
        User user = new User();
        user.setFirstName("Ali");
        user.setLastName("Valiyev");
        user.setUniversityNumber("2026-0001");
        student.setUser(user);
        student.setSpecialization(program);
        student.setAdmissionYear(2022);
        student.setStatus("GRADUATED");
        student.setGraduationYear(2026);
        givenEnrollments();

        TranscriptResponse t = new TranscriptService(enrollmentRepository, studentRepository, userRepository,
                examRetakeRepository, " Test University ").getTranscriptById(20);

        assertThat(t.getStudentName()).isEqualTo("Ali Valiyev");
        assertThat(t.getUniversityNumber()).isEqualTo("2026-0001");
        assertThat(t.getSpecializationName()).isEqualTo("Computer Science");
        assertThat(t.getDepartmentName()).isEqualTo("Engineering");
        assertThat(t.getStatus()).isEqualTo("GRADUATED");
        assertThat(t.getGraduationYear()).isEqualTo(2026);
        assertThat(t.getUniversityName()).isEqualTo("Test University");
        assertThat(service.getTranscriptById(20).getUniversityName()).as("not set").isNull();
    }

    @Test
    void semestersThatStartOnTheSameDayStayApart() {
        Enrollment a = enrollment("AA101", 3, "90", "A"), b = enrollment("BB101", 3, "90", "A"), c = enrollment("CC101", 3, "90", "A");
        a.getCourseSection().setSemester(semester(1, "Fall"));
        b.getCourseSection().setSemester(semester(2, "Evening fall"));
        c.getCourseSection().setSemester(semester(1, "Fall"));
        givenEnrollments(a, b, c);

        assertThat(service.getTranscriptByEmail(EMAIL).getCourses()).extracting(CourseGradeDetail::getCourseCode)
                .containsExactly("AA101", "CC101", "BB101");
    }

    private static com.educationalproject.studentlms.entity.Semester semester(int id, String name) {
        var semester = new com.educationalproject.studentlms.entity.Semester();
        semester.setId(id);
        semester.setName(name);
        semester.setStartDate(java.time.LocalDate.of(2026, 9, 15));
        return semester;
    }

    @Test
    void gpaIsCreditWeighted() {
        // A (4.0) x 4 credits + C (2.0) x 2 credits = 20 / 6 = 3.33
        givenEnrollments(
                enrollment("CS101", 4, "92.00", "A"),
                enrollment("MA101", 2, "74.50", "C"));

        TranscriptResponse t = service.getTranscriptByEmail(EMAIL);

        assertThat(t.getStudentId()).isEqualTo(20);
        assertThat(t.getCumulativeGpa()).isEqualByComparingTo("3.33");
        assertThat(t.getTotalCreditsCompleted()).isEqualTo(6);
        assertThat(t.getCourses()).extracting(CourseGradeDetail::getCourseCode).containsExactly("CS101", "MA101");
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"A, 4.00", "B, 3.00", "C, 2.00", "D, 1.00", "F, 0.00"})
    void letterToGradePoints(String letter, String expectedGpa) {
        givenEnrollments(enrollment("CS101", 3, "50", letter));

        assertThat(service.getTranscriptByEmail(EMAIL).getCumulativeGpa()).isEqualByComparingTo(expectedGpa);
    }

    @Test
    void failedCourseCountsTowardCreditsAndLowersGpa() {
        // A x 3 + F x 3 = 12 / 6 = 2.00
        givenEnrollments(
                enrollment("CS101", 3, "95", "A"),
                enrollment("PH101", 3, "40", "F"));

        TranscriptResponse t = service.getTranscriptByEmail(EMAIL);

        assertThat(t.getCumulativeGpa()).isEqualByComparingTo("2.00");
        assertThat(t.getTotalCreditsCompleted()).isEqualTo(6);
    }

    @Test
    void coursesWithoutFinalGradeAreLeftOut() {
        Enrollment inProgress = enrollment("CS201", 4, null, null);
        Enrollment onlyNumber = enrollment("CS202", 4, "88", null);
        givenEnrollments(enrollment("CS101", 3, "85", "B"), inProgress, onlyNumber);

        TranscriptResponse t = service.getTranscriptByEmail(EMAIL);

        assertThat(t.getCourses()).extracting(CourseGradeDetail::getCourseCode).containsExactly("CS101");
        assertThat(t.getTotalCreditsCompleted()).isEqualTo(3);
        assertThat(t.getCumulativeGpa()).isEqualByComparingTo("3.00");
    }

    @Test
    void noGradedCoursesGivesZeroGpa() {
        givenEnrollments();

        TranscriptResponse t = service.getTranscriptByEmail(EMAIL);

        assertThat(t.getCumulativeGpa()).isEqualByComparingTo("0");
        assertThat(t.getTotalCreditsCompleted()).isZero();
        assertThat(t.getCourses()).isEmpty();
    }

    @Test
    void courseWithoutCreditsCountsAsZeroCredits() {
        givenEnrollments(
                enrollment("CS101", 3, "95", "A"),
                enrollment("SEM01", null, "60", "D"));

        TranscriptResponse t = service.getTranscriptByEmail(EMAIL);

        assertThat(t.getCumulativeGpa()).isEqualByComparingTo("4.00");
        assertThat(t.getCourses()).hasSize(2);
        assertThat(t.getCourses().get(1).getCredits()).isZero();
    }

    @Test
    void oldestSemesterFirstAndEachCourseSaysWhenItWasTaken() {
        Enrollment again = enrollment("CS101", 3, "85", "B");
        Enrollment first = enrollment("CS101", 3, "40", "F");
        again.getCourseSection().setSemester(semester("Spring 2027", java.time.LocalDate.of(2027, 2, 1)));
        first.getCourseSection().setSemester(semester("Fall 2026", java.time.LocalDate.of(2026, 9, 1)));
        givenEnrollments(again, first);

        assertThat(service.getTranscriptByEmail(EMAIL).getCourses()).extracting(CourseGradeDetail::getSemester)
                .containsExactly("Fall 2026", "Spring 2027");
    }

    @Test
    void repeatedCourseCountsOnceWithTheBetterGrade() {
        Enrollment first = enrollment("CS101", 4, "92", "A");
        Enrollment again = enrollment("CS101", 4, "65", "D");
        first.getCourseSection().setSemester(semester("Fall 2026", java.time.LocalDate.of(2026, 9, 1)));
        again.getCourseSection().setSemester(semester("Spring 2027", java.time.LocalDate.of(2027, 2, 1)));
        givenEnrollments(first, again, enrollment("MA101", 4, "75", "C"));

        TranscriptResponse t = service.getTranscriptByEmail(EMAIL);

        // (A 4.0 x 4 + C 2.0 x 4) / 8; the D stays listed
        assertThat(t.getCumulativeGpa()).isEqualByComparingTo("3.00");
        assertThat(t.getTotalCreditsCompleted()).isEqualTo(8);
        assertThat(t.getCourses()).extracting(CourseGradeDetail::isCounted).containsExactly(true, false, true);
    }

    @Test
    void ofTwoEqualAttemptsTheLaterCounts() {
        Enrollment first = enrollment("CS101", 4, "85", "B");
        Enrollment again = enrollment("CS101", 4, "85.00", "B");
        first.getCourseSection().setSemester(semester("Fall 2026", java.time.LocalDate.of(2026, 9, 1)));
        again.getCourseSection().setSemester(semester("Spring 2027", java.time.LocalDate.of(2027, 2, 1)));
        givenEnrollments(first, again);

        TranscriptResponse t = service.getTranscriptByEmail(EMAIL);

        assertThat(t.getTotalCreditsCompleted()).isEqualTo(4);
        assertThat(t.getCourses()).extracting(CourseGradeDetail::isCounted).containsExactly(false, true);
    }

    private static com.educationalproject.studentlms.entity.Semester semester(String name, java.time.LocalDate start) {
        var s = new com.educationalproject.studentlms.entity.Semester();
        s.setName(name);
        s.setStartDate(start);
        return s;
    }

    @Test
    void courseDetailsAreFilledIn() {
        givenEnrollments(enrollment("CS101", 4, "91.25", "A"));

        CourseGradeDetail d = service.getTranscriptByEmail(EMAIL).getCourses().get(0);

        assertThat(d.getCourseName()).isEqualTo("CS101 course");
        assertThat(d.getSectionCode()).isEqualTo("CS101-A");
        assertThat(d.getCredits()).isEqualTo(4);
        assertThat(d.getFinalGrade()).isEqualByComparingTo("91.25");
        assertThat(d.getLetterGrade()).isEqualTo("A");
    }

    @Test
    void studentViewDoesNotSaveGpa() {
        givenEnrollments(enrollment("CS101", 3, "95", "A"));

        service.getTranscriptByEmail(EMAIL);

        verify(studentRepository, never()).save(any());
    }

    @Test
    void adminViewSavesNothing() {
        givenEnrollments(enrollment("CS101", 3, "85", "B"));

        TranscriptResponse t = service.getTranscriptById(20);

        assertThat(t.getCumulativeGpa()).isEqualByComparingTo("3.00");
        assertThat(student.getCurrentGpa()).isNull();
        verify(studentRepository, never()).save(any());
    }

    @Test
    void saveGpaStoresTheGpaOnTheStudent() {
        givenEnrollments(enrollment("CS101", 3, "85", "B"));

        service.saveGpa(student);

        assertThat(student.getCurrentGpa()).isEqualByComparingTo("3.00");
        verify(studentRepository).save(student);
    }

    @Test
    void onlySubmittedGradesOfCoursesNotDroppedCount() {
        Enrollment running = enrollment("CS101", 3, "26.10", "F");
        running.getCourseSection().setGradesSubmittedAt(null);
        Enrollment dropped = enrollment("MA101", 3, "40", "F");
        dropped.setStatus("DROPPED");
        givenEnrollments(running, dropped, enrollment("PH101", 4, "92", "A"));

        TranscriptResponse t = service.getTranscriptById(20);

        assertThat(t.getCourses()).extracting(CourseGradeDetail::getCourseCode).containsExactly("PH101");
        assertThat(t.getCumulativeGpa()).isEqualByComparingTo("4.00");
        assertThat(t.getTotalCreditsCompleted()).isEqualTo(4);
    }

    @Test
    void unknownStudentIdIsRejected() {
        when(studentRepository.findById(999)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTranscriptById(999))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Student not found");
    }

    @Test
    void userWithoutStudentProfileIsRejected() {
        when(studentRepository.findByUserId(1)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTranscriptByEmail(EMAIL))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No student profile");
    }

    // ---------- helpers ----------

    private void givenEnrollments(Enrollment... enrollments) {
        when(enrollmentRepository.findByStudentId(20)).thenReturn(List.of(enrollments));
    }

    private static Enrollment enrollment(String courseCode, Integer credits, String finalGrade, String letter) {
        Course course = new Course();
        course.setCourseCode(courseCode);
        course.setCourseName(courseCode + " course");
        course.setCredits(credits);
        CourseSection section = new CourseSection();
        section.setCourse(course);
        section.setSectionCode(courseCode + "-A");
        section.setGradesSubmittedAt(java.time.LocalDateTime.of(2027, 1, 20, 12, 0)); // submitted, so it counts

        Enrollment e = new Enrollment();
        e.setCourseSection(section);
        e.setStatus("ACTIVE");
        e.setFinalGrade(finalGrade == null ? null : new BigDecimal(finalGrade));
        e.setLetterGrade(letter);
        return e;
    }
}
