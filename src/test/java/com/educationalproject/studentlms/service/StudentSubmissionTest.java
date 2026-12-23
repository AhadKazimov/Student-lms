package com.educationalproject.studentlms.service;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.time.Clock;
import com.educationalproject.studentlms.dto.SubmissionResponse;
import com.educationalproject.studentlms.dto.SubmitAssignmentRequest;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Submission;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests for SubmissionService.submit: a student hands in work for an assessment. */
@ExtendWith(MockitoExtension.class)
class StudentSubmissionTest {

    final AuditService audit = org.mockito.Mockito.mock(AuditService.class);

    private static final String EMAIL = "student@uni.edu";

    @Mock UserRepository userRepository;
    @Mock StudentRepository studentRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock AssessmentRepository assessmentRepository;
    @Mock SubmissionRepository submissionRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;

    /** "Now" for these tests: 10 December 2026, 12:00. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 12, 0);

    private SubmissionService service;
    private Student student;
    private Assessment assessment;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1);
        student = new Student();
        student.setId(20);
        CourseSection section = new CourseSection();
        section.setId(5);
        assessment = new Assessment();
        assessment.setId(9);
        assessment.setTitle("Homework 1");
        assessment.setCourseSection(section);

        Clock fixed = Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        service = new SubmissionService(userRepository, studentRepository, teacherRepository, assessmentRepository,
                submissionRepository, enrollmentRepository, teacherCourseSectionRepository, fixed, audit,
                org.mockito.Mockito.mock(StoredFileService.class),
                org.mockito.Mockito.mock(com.educationalproject.studentlms.mail.Notifications.class));

        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(studentRepository.findByUserId(1)).thenReturn(Optional.of(student));
        lenient().when(assessmentRepository.findById(9)).thenReturn(Optional.of(assessment));
        lenient().when(enrollmentRepository.existsByStudentIdAndCourseSectionIdAndStatus(20, 5, "ACTIVE")).thenReturn(true);
        lenient().when(submissionRepository.save(any(Submission.class))).thenAnswer(inv -> {
            Submission s = inv.getArgument(0);
            s.setId(70);
            return s;
        });
    }

    @ParameterizedTest(name = "file={0}, text={1}")
    @CsvSource(value = {
            "https://files/hw1.pdf, NULL",
            "NULL, My answer is 42",
            "https://files/hw1.pdf, See attached"
    }, nullValues = "NULL")
    void submissionWithFileOrTextIsSaved(String fileUrl, String text) {
        SubmissionResponse r = service.submit(EMAIL, request(9, fileUrl, text));

        ArgumentCaptor<Submission> captor = ArgumentCaptor.forClass(Submission.class);
        verify(submissionRepository).save(captor.capture());
        assertThat(captor.getValue().getStudent()).isSameAs(student);
        assertThat(captor.getValue().getFileUrl()).isEqualTo(fileUrl);
        assertThat(captor.getValue().getTextAnswer()).isEqualTo(text);
        assertThat(r.getSubmissionId()).isEqualTo(70);
        assertThat(r.getStatus()).isEqualTo("SUBMITTED");
        assertThat(r.getAssessmentTitle()).isEqualTo("Homework 1");
        assertThat(r.getScore()).isNull();
    }

    @ParameterizedTest(name = "file=''{0}'', text=''{1}''")
    @CsvSource(value = {"NULL, NULL", "'  ', ''", "'', '   '"}, nullValues = "NULL")
    void emptySubmissionIsBadRequest(String fileUrl, String text) {
        assertThatThrownBy(() -> service.submit(EMAIL, request(9, fileUrl, text)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A submission needs a file, a fileUrl or a textAnswer");
        verify(submissionRepository, never()).save(any());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"javascript:alert(1)", "data:text/html,x", "files/hw1.pdf", "https://a b"})
    void onlyWebLinksAreAccepted(String link) {
        assertThatThrownBy(() -> service.submit(EMAIL, request(9, link, "My answer")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("fileUrl must be a link that starts with http:// or https://");
        verify(submissionRepository, never()).save(any());
    }

    // ---------- late submissions: accepted and marked ----------

    @Test
    void submissionTimeIsSetByTheApp() {
        SubmissionResponse r = service.submit(EMAIL, request(9, "https://f", null));

        ArgumentCaptor<Submission> captor = ArgumentCaptor.forClass(Submission.class);
        verify(submissionRepository).save(captor.capture());
        assertThat(captor.getValue().getSubmittedAt()).isEqualTo(NOW);
        assertThat(r.getSubmittedAt()).isEqualTo(NOW);
    }

    @Test
    void beforeDueDateIsNotLate() {
        assessment.setDueDate(NOW.plusDays(1));

        SubmissionResponse r = service.submit(EMAIL, request(9, "https://f", null));

        assertThat(r.isLate()).isFalse();
        assertThat(r.getDueDate()).isEqualTo(NOW.plusDays(1));
    }

    @Test
    void exactlyAtDueDateIsNotLate() {
        assessment.setDueDate(NOW);

        assertThat(service.submit(EMAIL, request(9, "https://f", null)).isLate()).isFalse();
    }

    @Test
    void afterDueDateIsAcceptedAndMarkedLate() {
        assessment.setDueDate(NOW.minusMinutes(1));

        SubmissionResponse r = service.submit(EMAIL, request(9, "https://f", null));

        verify(submissionRepository).save(any(Submission.class));
        assertThat(r.isLate()).isTrue();
        assertThat(r.getStatus()).isEqualTo("SUBMITTED");
    }

    @Test
    void assessmentWithoutDueDateIsNeverLate() {
        assessment.setDueDate(null);

        assertThat(service.submit(EMAIL, request(9, "https://f", null)).isLate()).isFalse();
    }

    @Test
    void missingAssessmentIdIsBadRequest() {
        assertThatThrownBy(() -> service.submit(EMAIL, request(null, "https://f", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("assessmentId is required");
    }

    @Test
    void unknownAssessmentIsBadRequest() {
        when(assessmentRepository.findById(404)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(EMAIL, request(404, "https://f", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Assessment not found");
    }

    @Test
    void studentNotEnrolledIsForbidden() {
        when(enrollmentRepository.existsByStudentIdAndCourseSectionIdAndStatus(20, 5, "ACTIVE")).thenReturn(false);

        assertThatThrownBy(() -> service.submit(EMAIL, request(9, "https://f", null)))
                .isInstanceOf(SecurityException.class);
        verify(submissionRepository, never()).save(any());
    }

    @Test
    void secondSubmissionIsAConflict() {
        when(submissionRepository.existsByAssessmentIdAndStudentId(9, 20)).thenReturn(true);

        assertThatThrownBy(() -> service.submit(EMAIL, request(9, "https://f", null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already submitted");
        verify(submissionRepository, never()).save(any());
    }

    private static SubmitAssignmentRequest request(Integer assessmentId, String fileUrl, String text) {
        SubmitAssignmentRequest r = new SubmitAssignmentRequest();
        r.setAssessmentId(assessmentId);
        r.setFileUrl(fileUrl);
        r.setTextAnswer(text);
        return r;
    }
}
