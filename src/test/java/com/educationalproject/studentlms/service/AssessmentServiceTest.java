package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.AssessmentResponse;
import com.educationalproject.studentlms.dto.CreateAssessmentRequest;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AssessmentRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Tests for AssessmentService.createAssessment: max points and weight must be valid. */
@ExtendWith(MockitoExtension.class)
class AssessmentServiceTest {

    private static final String EMAIL = "teacher@uni.edu";

    @Mock UserRepository userRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock CourseSectionRepository courseSectionRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;
    @Mock AssessmentRepository assessmentRepository;

    @Mock com.educationalproject.studentlms.repository.ExamRetakeRepository examRetakeRepository;
    @Mock AuditService audit;
    @Mock com.educationalproject.studentlms.mail.Notifications notifications;
    @InjectMocks AssessmentService service;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1);
        Teacher teacher = new Teacher();
        teacher.setId(100);
        CourseSection section = new CourseSection();
        section.setId(5);
        section.setSectionCode("CS101-A");
        section.setCourse(new com.educationalproject.studentlms.entity.Course());
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(teacherRepository.findByUserId(1)).thenReturn(Optional.of(teacher));
        lenient().when(courseSectionRepository.findById(5)).thenReturn(Optional.of(section));
        lenient().when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(true);
        lenient().when(assessmentRepository.save(any(Assessment.class))).thenAnswer(inv -> {
            Assessment a = inv.getArgument(0);
            a.setId(9);
            return a;
        });
    }

    @Test
    void validAssessmentIsCreated() {
        AssessmentResponse r = service.createAssessment(EMAIL, request("100", "40"));

        assertThat(r.getAssessmentId()).isEqualTo(9);
        assertThat(r.getType()).isEqualTo("MIDTERM");
        assertThat(r.getMaxPoints()).isEqualByComparingTo("100");
        assertThat(r.getWeight()).isEqualByComparingTo("40");
        assertThat(r.getSectionCode()).isEqualTo("CS101-A");
    }

    @Test
    void weightOf100IsAllowed() {
        assertThat(service.createAssessment(EMAIL, request("50", "100")).getWeight()).isEqualByComparingTo("100");
    }

    @ParameterizedTest(name = "maxPoints={0}")
    @CsvSource(value = {"NULL", "0", "-5"}, nullValues = "NULL")
    void invalidMaxPointsIsRejected(String maxPoints) {
        assertThatThrownBy(() -> service.createAssessment(EMAIL, request(maxPoints, "40")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxPoints must be greater than 0");
        verify(assessmentRepository, never()).save(any());
    }

    @ParameterizedTest(name = "weight={0}")
    @CsvSource(value = {"NULL", "0", "-1", "100.01"}, nullValues = "NULL")
    void invalidWeightIsRejected(String weight) {
        assertThatThrownBy(() -> service.createAssessment(EMAIL, request("100", weight)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("weight must be greater than 0 and at most 100");
        verify(assessmentRepository, never()).save(any());
    }

    @Test
    void missingTitleIsBadRequest() {
        CreateAssessmentRequest r = request("100", "40");
        r.setTitle("  ");

        assertThatThrownBy(() -> service.createAssessment(EMAIL, r))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("title is required");
        verify(assessmentRepository, never()).save(any());
    }

    @Test
    void unknownTypeListsAllowedTypes() {
        CreateAssessmentRequest r = request("100", "40");
        r.setType("essay");

        assertThatThrownBy(() -> service.createAssessment(EMAIL, r))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("type must be one of HOMEWORK, QUIZ, MIDTERM, FINAL, PROJECT, PRESENTATION");
        verify(assessmentRepository, never()).save(any());
    }

    @Test
    void missingTypeIsBadRequestNotACrash() {
        CreateAssessmentRequest r = request("100", "40");
        r.setType(null);

        assertThatThrownBy(() -> service.createAssessment(EMAIL, r))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("type is required");
    }

    @Test
    void badDueDateIsBadRequestNotACrash() {
        CreateAssessmentRequest r = request("100", "40");
        r.setDueDate("tomorrow");

        assertThatThrownBy(() -> service.createAssessment(EMAIL, r))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("dueDate must be a date and time like 2026-12-31T23:59");
        verify(assessmentRepository, never()).save(any());
    }

    @Test
    void validDueDateIsStoredAndBlankMeansNone() {
        ArgumentCaptor<Assessment> captor = ArgumentCaptor.forClass(Assessment.class);

        CreateAssessmentRequest withDate = request("100", "40");
        withDate.setDueDate("2026-12-20T18:00");
        service.createAssessment(EMAIL, withDate);

        CreateAssessmentRequest blank = request("100", "40");
        blank.setDueDate("  ");
        service.createAssessment(EMAIL, blank);

        verify(assessmentRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues().get(0).getDueDate()).isEqualTo(LocalDateTime.of(2026, 12, 20, 18, 0));
        assertThat(captor.getAllValues().get(1).getDueDate()).isNull();
    }

    private static CreateAssessmentRequest request(String maxPoints, String weight) {
        CreateAssessmentRequest r = new CreateAssessmentRequest();
        r.setCourseSectionId(5);
        r.setTitle("Midterm");
        r.setType("midterm");
        r.setMaxPoints(maxPoints == null ? null : new BigDecimal(maxPoints));
        r.setWeight(weight == null ? null : new BigDecimal(weight));
        return r;
    }
}
