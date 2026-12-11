package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.dto.SubmitFeedbackRequest;
import com.educationalproject.studentlms.dto.TeacherFeedbackResponse;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.TeacherFeedback;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.TeacherFeedbackRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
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
class TeacherFeedbackServiceTest {

    private static final String EMAIL = "student@uni.edu";

    @Mock UserRepository userRepository;
    @Mock StudentRepository studentRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock CourseSectionRepository courseSectionRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock TeacherFeedbackRepository teacherFeedbackRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;

    @InjectMocks TeacherFeedbackService service;

    private Student student;
    private Teacher teacher;
    private CourseSection section;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1);
        student = new Student();
        student.setId(20);
        teacher = new Teacher();
        teacher.setId(100);
        section = new CourseSection();
        section.setId(5);
        section.setSectionCode("CS101-A");

        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(studentRepository.findByUserId(1)).thenReturn(Optional.of(student));
        lenient().when(courseSectionRepository.findById(5)).thenReturn(Optional.of(section));
        lenient().when(teacherRepository.findById(100)).thenReturn(Optional.of(teacher));
        lenient().when(enrollmentRepository.existsByStudentIdAndCourseSectionId(20, 5)).thenReturn(true);
        lenient().when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(true);
        lenient().when(teacherFeedbackRepository.save(any(TeacherFeedback.class))).thenAnswer(inv -> {
            TeacherFeedback f = inv.getArgument(0);
            f.setId(77);
            return f;
        });
    }

    // ---------- submit ----------

    @Test
    void enrolledStudentSubmitsFeedback() {
        TeacherFeedbackResponse r = service.submit(EMAIL, request(4, "Clear lectures"));

        ArgumentCaptor<TeacherFeedback> captor = ArgumentCaptor.forClass(TeacherFeedback.class);
        verify(teacherFeedbackRepository).save(captor.capture());
        TeacherFeedback saved = captor.getValue();
        assertThat(saved.getStudent()).isSameAs(student);
        assertThat(saved.getTeacher()).isSameAs(teacher);
        assertThat(saved.getCourseSection()).isSameAs(section);

        assertThat(r.getFeedbackId()).isEqualTo(77);
        assertThat(r.getRating()).isEqualTo(4);
        assertThat(r.getComment()).isEqualTo("Clear lectures");
        assertThat(r.getSectionCode()).isEqualTo("CS101-A");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 5})
    void ratingBoundsAreAccepted(int rating) {
        assertThat(service.submit(EMAIL, request(rating, null)).getRating()).isEqualTo(rating);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 6, -1})
    void ratingOutsideOneToFiveIsRejected(int rating) {
        assertThatThrownBy(() -> service.submit(EMAIL, request(rating, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Rating must be between 1 and 5");
        verify(teacherFeedbackRepository, never()).save(any());
    }

    @Test
    void studentNotEnrolledIsForbidden() {
        when(enrollmentRepository.existsByStudentIdAndCourseSectionId(20, 5)).thenReturn(false);

        assertThatThrownBy(() -> service.submit(EMAIL, request(5, null)))
                .isInstanceOf(SecurityException.class);
        verify(teacherFeedbackRepository, never()).save(any());
    }

    @Test
    void unknownTeacherIsRejected() {
        when(teacherRepository.findById(100)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(EMAIL, request(5, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Teacher not found");
    }

    @Test
    void unknownSectionIsRejected() {
        when(courseSectionRepository.findById(5)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.submit(EMAIL, request(5, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Course section not found");
    }

    @Test
    void missingRatingIsBadRequestNotACrash() {
        assertThatThrownBy(() -> service.submit(EMAIL, request(null, "no rating")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("rating is required");
        verify(teacherFeedbackRepository, never()).save(any());
    }

    @Test
    void teacherWhoDoesNotTeachTheSectionCannotBeRated() {
        when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(false);

        assertThatThrownBy(() -> service.submit(EMAIL, request(5, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("This teacher does not teach this course section");
        verify(teacherFeedbackRepository, never()).save(any());
    }

    @Test
    void secondFeedbackForSameTeacherAndSectionIsAConflict() {
        when(teacherFeedbackRepository.existsByStudentIdAndTeacherIdAndCourseSectionId(20, 100, 5)).thenReturn(true);

        assertThatThrownBy(() -> service.submit(EMAIL, request(4, "again")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already given feedback");
        verify(teacherFeedbackRepository, never()).save(any());
    }

    // ---------- getFeedbackForTeacher ----------

    @Test
    void listsFeedbackForTeacher() {
        when(teacherFeedbackRepository.findByTeacherId(100)).thenReturn(List.of(
                feedback(1, 5, "Great"),
                feedback(2, 3, null)));

        List<TeacherFeedbackResponse> result = service.getFeedbackForTeacher(100);

        assertThat(result).extracting(TeacherFeedbackResponse::getRating).containsExactly(5, 3);
        assertThat(result).extracting(TeacherFeedbackResponse::getSectionCode).containsOnly("CS101-A");
    }

    @Test
    void feedbackResponseDoesNotRevealTheStudent() {
        // Feedback is anonymous to the reader: the response type has no student fields at all
        assertThat(TeacherFeedbackResponse.class.getDeclaredFields())
                .extracting(java.lang.reflect.Field::getName)
                .noneMatch(name -> name.toLowerCase().contains("student"));
    }

    @Test
    void teacherWithoutFeedbackGetsEmptyList() {
        when(teacherFeedbackRepository.findByTeacherId(100)).thenReturn(List.of());

        assertThat(service.getFeedbackForTeacher(100)).isEmpty();
    }

    // ---------- helpers ----------

    private static SubmitFeedbackRequest request(Integer rating, String comment) {
        SubmitFeedbackRequest r = new SubmitFeedbackRequest();
        r.setTeacherId(100);
        r.setCourseSectionId(5);
        r.setRating(rating);
        r.setComment(comment);
        return r;
    }

    private TeacherFeedback feedback(int id, int rating, String comment) {
        TeacherFeedback f = new TeacherFeedback();
        f.setId(id);
        f.setRating(rating);
        f.setComment(comment);
        f.setCourseSection(section);
        f.setStudent(student);
        f.setTeacher(teacher);
        return f;
    }
}
