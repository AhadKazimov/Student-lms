package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.ExamResponse;
import com.educationalproject.studentlms.dto.ReviewExamRequest;
import com.educationalproject.studentlms.dto.SubmitExamRequest;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.ExamSubmission;
import com.educationalproject.studentlms.entity.ExamSubmission.ExamStatus;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.ExamSubmissionRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
class ExamSubmissionServiceTest {

    private static final String EMAIL = "teacher@uni.edu";

    @Mock StoredFileService storedFiles;
    @Mock UserRepository userRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock CourseSectionRepository courseSectionRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;
    @Mock ExamSubmissionRepository examRepository;

    @Mock AuditService audit;
    @Mock com.educationalproject.studentlms.mail.Notifications notifications;
    @InjectMocks ExamSubmissionService service;

    private Teacher teacher;
    private CourseSection section;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1);
        teacher = new Teacher();
        teacher.setId(100);
        teacher.setUser(user);
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(teacherRepository.findByUserId(1)).thenReturn(Optional.of(teacher));

        Course course = new Course();
        course.setCourseCode("CS101");
        section = new CourseSection();
        section.setId(5);
        section.setCourse(course);
        lenient().when(courseSectionRepository.findById(5)).thenReturn(Optional.of(section));

        lenient().when(examRepository.save(any(ExamSubmission.class))).thenAnswer(inv -> {
            ExamSubmission e = inv.getArgument(0);
            if (e.getId() == null) e.setId(500);
            return e;
        });
    }

    // ---------- submit ----------

    @Test
    void submitCreatesPendingExamWithUppercasedType() {
        teachesSection(true);

        ExamResponse r = service.submit(EMAIL, submitRequest(5, "midterm", "https://files/mid.pdf"));

        ArgumentCaptor<ExamSubmission> captor = ArgumentCaptor.forClass(ExamSubmission.class);
        verify(examRepository).save(captor.capture());
        assertThat(captor.getValue().getTeacher()).isSameAs(teacher);
        assertThat(captor.getValue().getCourseSection()).isSameAs(section);

        assertThat(r.getExamId()).isEqualTo(500);
        assertThat(r.getExamType()).isEqualTo("MIDTERM");
        assertThat(r.getStatus()).isEqualTo("PENDING");
        assertThat(r.getCourseCode()).isEqualTo("CS101");
        assertThat(r.getCourseSectionId()).isEqualTo(5);
        assertThat(r.getTeacherId()).isEqualTo(100);
        assertThat(r.getFileUrl()).isEqualTo("https://files/mid.pdf");
    }

    @Test
    void submitForSectionNotTaughtIsForbidden() {
        teachesSection(false);

        assertThatThrownBy(() -> service.submit(EMAIL, submitRequest(5, "FINAL", "https://f")))
                .isInstanceOf(SecurityException.class);
        verify(examRepository, never()).save(any());
    }

    @Test
    void submitForUnknownSection() {
        when(courseSectionRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(EMAIL, submitRequest(99, "FINAL", "https://f")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Course section not found");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void submitRequiresExamType(String examType) {
        teachesSection(true);

        assertThatThrownBy(() -> service.submit(EMAIL, submitRequest(5, examType, "https://f")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("examType is required");
        verify(examRepository, never()).save(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void submitRequiresFileUrl(String fileUrl) {
        teachesSection(true);

        assertThatThrownBy(() -> service.submit(EMAIL, submitRequest(5, "FINAL", fileUrl)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("An exam paper needs a file or a fileUrl");
    }

    @Test
    void submitByUserWithoutTeacherProfile() {
        when(teacherRepository.findByUserId(1)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(EMAIL, submitRequest(5, "FINAL", "https://f")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No teacher profile");
    }

    // ---------- myExams / listForAdmin ----------

    @Test
    void myExamsReturnsOnlyThisTeachersExams() {
        when(examRepository.findByTeacherId(100)).thenReturn(List.of(exam(1, ExamStatus.PENDING), exam(2, ExamStatus.APPROVED)));

        List<ExamResponse> result = service.myExams(EMAIL);

        assertThat(result).extracting(ExamResponse::getExamId).containsExactly(1, 2);
    }

    @Test
    void adminListWithoutStatusReturnsAll() {
        when(examRepository.findAll()).thenReturn(List.of(exam(1, ExamStatus.PENDING), exam(2, ExamStatus.REJECTED)));

        assertThat(service.listForAdmin(null)).hasSize(2);
        assertThat(service.listForAdmin("  ")).hasSize(2);
    }

    @Test
    void adminListFiltersByStatusCaseInsensitive() {
        when(examRepository.findByStatus(ExamStatus.PENDING)).thenReturn(List.of(exam(1, ExamStatus.PENDING)));

        List<ExamResponse> result = service.listForAdmin("pending");

        assertThat(result).singleElement().extracting(ExamResponse::getStatus).isEqualTo("PENDING");
    }

    @Test
    void adminListWithUnknownStatusIsBadRequest() {
        assertThatThrownBy(() -> service.listForAdmin("archived"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("status must be one of PENDING, APPROVED, REJECTED");
    }

    // ---------- review ----------

    @Test
    void approvePendingExam() {
        ExamSubmission exam = exam(7, ExamStatus.PENDING);
        when(examRepository.findById(7)).thenReturn(Optional.of(exam));

        ExamResponse r = service.review(7, reviewRequest("approved", null));

        assertThat(r.getStatus()).isEqualTo("APPROVED");
        assertThat(exam.getStatus()).isEqualTo(ExamStatus.APPROVED);
        verify(examRepository).save(exam);
    }

    @Test
    void rejectPendingExamWithComment() {
        ExamSubmission exam = exam(7, ExamStatus.PENDING);
        when(examRepository.findById(7)).thenReturn(Optional.of(exam));

        ExamResponse r = service.review(7, reviewRequest("REJECTED", "Question 3 is ambiguous"));

        assertThat(r.getStatus()).isEqualTo("REJECTED");
        assertThat(r.getAdminComment()).isEqualTo("Question 3 is ambiguous");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void rejectWithoutCommentIsBadRequest(String comment) {
        when(examRepository.findById(7)).thenReturn(Optional.of(exam(7, ExamStatus.PENDING)));

        assertThatThrownBy(() -> service.review(7, reviewRequest("REJECTED", comment)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("comment is required");
        verify(examRepository, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource(value = {"PENDING", "maybe", "NULL"}, nullValues = "NULL")
    void invalidDecisionIsBadRequest(String decision) {
        when(examRepository.findById(7)).thenReturn(Optional.of(exam(7, ExamStatus.PENDING)));

        assertThatThrownBy(() -> service.review(7, reviewRequest(decision, "c")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("APPROVED or REJECTED");
        verify(examRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = ExamStatus.class, names = {"APPROVED", "REJECTED"})
    void alreadyReviewedExamCannotBeReviewedAgain(ExamStatus current) {
        when(examRepository.findById(7)).thenReturn(Optional.of(exam(7, current)));

        assertThatThrownBy(() -> service.review(7, reviewRequest("APPROVED", null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already " + current);
        verify(examRepository, never()).save(any());
    }

    @Test
    void reviewUnknownExam() {
        when(examRepository.findById(404)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.review(404, reviewRequest("APPROVED", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Exam submission not found");
    }

    // ---------- helpers ----------

    private void teachesSection(boolean teaches) {
        when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(teaches);
    }

    private ExamSubmission exam(int id, ExamStatus status) {
        ExamSubmission e = new ExamSubmission();
        e.setId(id);
        e.setCourseSection(section);
        e.setTeacher(teacher);
        e.setExamType("FINAL");
        e.setFileUrl("https://files/" + id);
        e.setStatus(status);
        return e;
    }

    private static SubmitExamRequest submitRequest(Integer sectionId, String type, String fileUrl) {
        SubmitExamRequest r = new SubmitExamRequest();
        r.setCourseSectionId(sectionId);
        r.setExamType(type);
        r.setFileUrl(fileUrl);
        return r;
    }

    private static ReviewExamRequest reviewRequest(String decision, String comment) {
        ReviewExamRequest r = new ReviewExamRequest();
        r.setDecision(decision);
        r.setComment(comment);
        return r;
    }
}
