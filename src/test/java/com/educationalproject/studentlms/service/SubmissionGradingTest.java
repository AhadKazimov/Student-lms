package com.educationalproject.studentlms.service;

import java.time.LocalDateTime;
import com.educationalproject.studentlms.dto.GradeSubmissionRequest;
import com.educationalproject.studentlms.dto.SubmissionResponse;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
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
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests for SubmissionService.grade: who may grade, and which scores are accepted. */
@ExtendWith(MockitoExtension.class)
class SubmissionGradingTest {

    private static final String EMAIL = "teacher@uni.edu";

    @Mock UserRepository userRepository;
    @Mock StudentRepository studentRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock AssessmentRepository assessmentRepository;
    @Mock SubmissionRepository submissionRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;

    @Mock AuditService audit;
    @Mock com.educationalproject.studentlms.mail.Notifications notifications;
    @InjectMocks SubmissionService service;

    private Submission submission;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1);
        Teacher teacher = new Teacher();
        teacher.setId(100);
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(teacherRepository.findByUserId(1)).thenReturn(Optional.of(teacher));

        CourseSection section = new CourseSection();
        section.setId(5);
        section.setCourse(new com.educationalproject.studentlms.entity.Course());
        Assessment assessment = new Assessment();
        assessment.setTitle("Quiz 1");
        assessment.setMaxPoints(new BigDecimal("20"));
        assessment.setCourseSection(section);

        submission = new Submission();
        submission.setId(42);
        submission.setAssessment(assessment);
        submission.setStatus("SUBMITTED");
        submission.setStudent(new com.educationalproject.studentlms.entity.Student());
        lenient().when(submissionRepository.findById(42)).thenReturn(Optional.of(submission));
        lenient().when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(true);
        lenient().when(submissionRepository.save(any(Submission.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "12.5", "20"})
    void validScoreIsSaved(String score) {
        SubmissionResponse r = service.grade(EMAIL, request(score, "Good work"));

        assertThat(r.getStatus()).isEqualTo("GRADED");
        assertThat(r.getScore()).isEqualByComparingTo(score);
        assertThat(r.getFeedback()).isEqualTo("Good work");
        verify(submissionRepository).save(submission);
    }

    @Test
    void lateFlagIsKeptWhenGrading() {
        submission.setSubmittedAt(LocalDateTime.of(2026, 12, 2, 9, 0));
        submission.getAssessment().setDueDate(LocalDateTime.of(2026, 12, 1, 23, 59));

        SubmissionResponse r = service.grade(EMAIL, request("15", null));

        assertThat(r.isLate()).isTrue();
        assertThat(r.getStatus()).isEqualTo("GRADED");
    }

    @Test
    void missingScoreIsRejected() {
        assertThatThrownBy(() -> service.grade(EMAIL, request(null, "x")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("score is required");
        assertThat(submission.getStatus()).isEqualTo("SUBMITTED");
        verify(submissionRepository, never()).save(any());
    }

    @Test
    void negativeScoreIsRejected() {
        assertThatThrownBy(() -> service.grade(EMAIL, request("-1", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot be negative");
        verify(submissionRepository, never()).save(any());
    }

    @Test
    void scoreAboveMaxPointsIsRejected() {
        assertThatThrownBy(() -> service.grade(EMAIL, request("20.01", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot exceed")
                .hasMessageContaining("20");
        verify(submissionRepository, never()).save(any());
    }

    @Test
    void teacherWhoDoesNotTeachSectionIsForbidden() {
        when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(false);

        assertThatThrownBy(() -> service.grade(EMAIL, request("10", null)))
                .isInstanceOf(SecurityException.class);
        verify(submissionRepository, never()).save(any());
    }

    private static GradeSubmissionRequest request(String score, String feedback) {
        GradeSubmissionRequest r = new GradeSubmissionRequest();
        r.setSubmissionId(42);
        r.setScore(score == null ? null : new BigDecimal(score));
        r.setFeedback(feedback);
        r.setVersion(0);
        return r;
    }
}
