package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.dto.AssessmentGradeDetail;
import com.educationalproject.studentlms.dto.FinalGradeResponse;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AssessmentRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.SubmissionRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GradeCalculationServiceTest {

    private static final int SECTION = 5;
    private static final int STUDENT = 20;

    @Mock AssessmentRepository assessmentRepository;
    @Mock SubmissionRepository submissionRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock StudentRepository studentRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock UserRepository userRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;

    @Mock com.educationalproject.studentlms.repository.ExamRetakeRepository examRetakeRepository;
    @Mock AuditService audit;
    @InjectMocks GradeCalculationService service;

    @BeforeEach
    void setUp() {
        User teacherUser = new User();
        teacherUser.setId(1);
        Teacher teacher = new Teacher();
        teacher.setId(100);
        lenient().when(userRepository.findByEmail("teacher@uni.edu")).thenReturn(Optional.of(teacherUser));
        lenient().when(teacherRepository.findByUserId(1)).thenReturn(Optional.of(teacher));

        User studentUser = new User();
        studentUser.setId(2);
        Student student = new Student();
        student.setId(STUDENT);
        lenient().when(userRepository.findByEmail("student@uni.edu")).thenReturn(Optional.of(studentUser));
        lenient().when(studentRepository.findByUserId(2)).thenReturn(Optional.of(student));
    }

    // ---------- calculation ----------

    @Test
    void weightedFinalGradeFromGradedSubmissions() {
        // midterm 40% : 80/100 -> 32.00 ; final 60% : 45/50 -> 54.00 ; total 86.00 -> B
        Assessment midterm = assessment(1, "Midterm", Assessment.AssessmentType.MIDTERM, "100", "40");
        Assessment fin = assessment(2, "Final", Assessment.AssessmentType.FINAL, "50", "60");
        givenAssessments(midterm, fin);
        givenSubmission(1, "GRADED", "80");
        givenSubmission(2, "GRADED", "45");
        studentIsEnrolled();

        FinalGradeResponse r = service.studentViewGrade("student@uni.edu", SECTION);

        assertThat(r.getFinalGrade()).isEqualByComparingTo("86.00");
        assertThat(r.getLetterGrade()).isEqualTo("B");
        assertThat(r.getGradedPercent()).isEqualByComparingTo("86.00");
        assertThat(r.getGradedLetter()).isEqualTo("B");
        assertThat(r.getStudentId()).isEqualTo(STUDENT);
        assertThat(r.getCourseSectionId()).isEqualTo(SECTION);
        assertThat(r.getBreakdown()).extracting(AssessmentGradeDetail::getContribution)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("32.00"), new BigDecimal("54.00"));
    }

    @Test
    void ungradedAndMissingSubmissionsCountAsZero() {
        Assessment hw = assessment(1, "HW", Assessment.AssessmentType.HOMEWORK, "10", "20");
        Assessment quiz = assessment(2, "Quiz", Assessment.AssessmentType.QUIZ, "10", "30");
        Assessment fin = assessment(3, "Final", Assessment.AssessmentType.FINAL, "100", "50");
        givenAssessments(hw, quiz, fin);
        givenSubmission(1, "GRADED", "10");      // full marks -> 20
        givenSubmission(2, "SUBMITTED", "9");    // not graded yet -> 0
        when(submissionRepository.findByAssessmentIdAndStudentId(3, STUDENT)).thenReturn(Optional.empty());
        studentIsEnrolled();

        FinalGradeResponse r = service.studentViewGrade("student@uni.edu", SECTION);

        assertThat(r.getFinalGrade()).isEqualByComparingTo("20.00");
        assertThat(r.getLetterGrade()).isEqualTo("F");
        // Full marks on everything graded so far: on track for an A, though the total so far is an F.
        assertThat(r.getGradedPercent()).isEqualByComparingTo("100.00");
        assertThat(r.getGradedLetter()).isEqualTo("A");
        assertThat(r.getBreakdown()).extracting(AssessmentGradeDetail::getStatus)
                .containsExactly("GRADED", "SUBMITTED_NOT_GRADED", "NOT_SUBMITTED");
        assertThat(r.getBreakdown().get(1).getScore()).isNull();
    }

    @Test
    void nothingGradedYetHasNoGradeSoFar() {
        givenAssessments(assessment(1, "Only", Assessment.AssessmentType.PROJECT, "10", "100"));
        givenSubmission(1, "SUBMITTED", "9");
        studentIsEnrolled();

        FinalGradeResponse r = service.studentViewGrade("student@uni.edu", SECTION);

        assertThat(r.getGradedPercent()).isNull();
        assertThat(r.getGradedLetter()).isNull();
    }

    @Test
    void roundsToTwoDecimals() {
        // 2/3 of 100% = 66.666... -> 66.67
        givenAssessments(assessment(1, "Only", Assessment.AssessmentType.PROJECT, "3", "100"));
        givenSubmission(1, "GRADED", "2");
        studentIsEnrolled();

        FinalGradeResponse r = service.studentViewGrade("student@uni.edu", SECTION);

        assertThat(r.getFinalGrade()).isEqualByComparingTo("66.67");
        assertThat(r.getFinalGrade().scale()).isEqualTo(2);
        assertThat(r.getLetterGrade()).isEqualTo("D");
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "100, A", "90, A", "89.99, B", "80, B", "79.99, C", "70, C",
            "69.99, D", "60, D", "59.99, F", "0, F"
    })
    void letterGradeBoundaries(String score, String expectedLetter) {
        givenAssessments(assessment(1, "Only", Assessment.AssessmentType.FINAL, "100", "100"));
        givenSubmission(1, "GRADED", score);
        studentIsEnrolled();

        FinalGradeResponse r = service.studentViewGrade("student@uni.edu", SECTION);

        assertThat(r.getLetterGrade()).isEqualTo(expectedLetter);
    }

    @Test
    void weightsMustSumTo100() {
        givenAssessments(
                assessment(1, "A", Assessment.AssessmentType.QUIZ, "10", "30"),
                assessment(2, "B", Assessment.AssessmentType.FINAL, "10", "60"));
        studentIsEnrolled();

        assertThatThrownBy(() -> service.studentViewGrade("student@uni.edu", SECTION))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sum to 90");
    }

    @Test
    void weightsWithDecimalScaleStillCountAs100() {
        givenAssessments(
                assessment(1, "A", Assessment.AssessmentType.QUIZ, "10", "33.50"),
                assessment(2, "B", Assessment.AssessmentType.FINAL, "10", "66.50"));
        givenSubmission(1, "GRADED", "10");
        givenSubmission(2, "GRADED", "10");
        studentIsEnrolled();

        assertThat(service.studentViewGrade("student@uni.edu", SECTION).getFinalGrade())
                .isEqualByComparingTo("100.00");
    }

    @Test
    void sectionWithNoAssessmentsIsRejected() {
        givenAssessments();
        studentIsEnrolled();

        assertThatThrownBy(() -> service.studentViewGrade("student@uni.edu", SECTION))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sum to 0");
    }

    @Test
    void assessmentWithZeroMaxPointsIsAConflictNotACrash() {
        givenAssessments(
                assessment(1, "Broken quiz", Assessment.AssessmentType.QUIZ, "0", "50"),
                assessment(2, "Final", Assessment.AssessmentType.FINAL, "100", "50"));
        studentIsEnrolled();

        assertThatThrownBy(() -> service.studentViewGrade("student@uni.edu", SECTION))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Broken quiz")
                .hasMessageContaining("max points");
    }

    @Test
    void assessmentWithNullMaxPointsIsAConflictNotACrash() {
        Assessment a = assessment(1, "No max", Assessment.AssessmentType.FINAL, "1", "100");
        a.setMaxPoints(null);
        givenAssessments(a);
        studentIsEnrolled();

        assertThatThrownBy(() -> service.studentViewGrade("student@uni.edu", SECTION))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No max");
    }

    @Test
    void gradedSubmissionWithoutScoreCountsAsNotGraded() {
        givenAssessments(
                assessment(1, "HW", Assessment.AssessmentType.HOMEWORK, "10", "50"),
                assessment(2, "Final", Assessment.AssessmentType.FINAL, "100", "50"));
        Submission noScore = new Submission();
        noScore.setStatus("GRADED");
        noScore.setScore(null);
        when(submissionRepository.findByAssessmentIdAndStudentId(1, STUDENT)).thenReturn(Optional.of(noScore));
        givenSubmission(2, "GRADED", "100");
        studentIsEnrolled();

        FinalGradeResponse r = service.studentViewGrade("student@uni.edu", SECTION);

        assertThat(r.getFinalGrade()).isEqualByComparingTo("50.00");
        assertThat(r.getBreakdown().get(0).getStatus()).isEqualTo("SUBMITTED_NOT_GRADED");
        assertThat(r.getBreakdown().get(0).getContribution()).isEqualByComparingTo("0");
    }

    // ---------- studentViewGrade permissions ----------

    @Test
    void studentNotEnrolledIsForbidden() {
        when(enrollmentRepository.existsByStudentIdAndCourseSectionId(STUDENT, SECTION)).thenReturn(false);

        assertThatThrownBy(() -> service.studentViewGrade("student@uni.edu", SECTION))
                .isInstanceOf(SecurityException.class);
        verify(assessmentRepository, never()).findByCourseSectionId(anyInt());
    }

    @Test
    void studentViewDoesNotSaveAnything() {
        givenAssessments(assessment(1, "Only", Assessment.AssessmentType.FINAL, "100", "100"));
        givenSubmission(1, "GRADED", "95");
        studentIsEnrolled();

        service.studentViewGrade("student@uni.edu", SECTION);

        verify(enrollmentRepository, never()).save(any());
    }

    // ---------- teacherCalculate ----------

    @Test
    void teacherCalculateStoresGradeOnEnrollment() {
        when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, SECTION)).thenReturn(true);
        givenAssessments(assessment(1, "Only", Assessment.AssessmentType.FINAL, "100", "100"));
        givenSubmission(1, "GRADED", "91.5");
        Enrollment enrollment = new Enrollment();
        enrollment.setCourseSection(new CourseSection());
        when(enrollmentRepository.findByStudentIdAndCourseSectionId(STUDENT, SECTION)).thenReturn(Optional.of(enrollment));

        FinalGradeResponse r = service.teacherCalculate("teacher@uni.edu", SECTION, STUDENT);

        assertThat(r.getFinalGrade()).isEqualByComparingTo("91.50");
        assertThat(enrollment.getFinalGrade()).isEqualByComparingTo("91.50");
        assertThat(enrollment.getLetterGrade()).isEqualTo("A");
        verify(enrollmentRepository).save(enrollment);
    }

    @Test
    void teacherWhoDoesNotTeachSectionIsForbidden() {
        when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, SECTION)).thenReturn(false);

        assertThatThrownBy(() -> service.teacherCalculate("teacher@uni.edu", SECTION, STUDENT))
                .isInstanceOf(SecurityException.class);
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    void teacherCalculateForStudentNotEnrolled() {
        when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, SECTION)).thenReturn(true);
        givenAssessments(assessment(1, "Only", Assessment.AssessmentType.FINAL, "100", "100"));
        when(submissionRepository.findByAssessmentIdAndStudentId(1, STUDENT)).thenReturn(Optional.empty());
        when(enrollmentRepository.findByStudentIdAndCourseSectionId(STUDENT, SECTION)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.teacherCalculate("teacher@uni.edu", SECTION, STUDENT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Enrollment not found");
    }

    @Test
    void unknownUserIsRejected() {
        when(userRepository.findByEmail("ghost@uni.edu")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.teacherCalculate("ghost@uni.edu", SECTION, STUDENT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("User not found");
    }

    // ---------- helpers ----------

    private void studentIsEnrolled() {
        when(enrollmentRepository.existsByStudentIdAndCourseSectionId(STUDENT, SECTION)).thenReturn(true);
    }

    private void givenAssessments(Assessment... assessments) {
        when(assessmentRepository.findByCourseSectionId(SECTION)).thenReturn(List.of(assessments));
    }

    private void givenSubmission(int assessmentId, String status, String score) {
        Submission s = new Submission();
        s.setStatus(status);
        s.setScore(new BigDecimal(score));
        when(submissionRepository.findByAssessmentIdAndStudentId(assessmentId, STUDENT)).thenReturn(Optional.of(s));
    }

    private static Assessment assessment(int id, String title, Assessment.AssessmentType type,
                                         String maxPoints, String weight) {
        Assessment a = new Assessment();
        a.setId(id);
        a.setTitle(title);
        a.setType(type);
        a.setMaxPoints(new BigDecimal(maxPoints));
        a.setWeight(new BigDecimal(weight));
        return a;
    }
}
