package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.EnrollRequest;
import com.educationalproject.studentlms.dto.EnrollmentResponse;
import com.educationalproject.studentlms.dto.MaterialResponse;
import com.educationalproject.studentlms.entity.Course;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Material;
import com.educationalproject.studentlms.entity.Semester;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.ClassScheduleRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.MaterialRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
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
class StudentEnrollmentServiceTest {

    private static final String EMAIL = "student@uni.edu";

    @Mock StoredFileService storedFiles;
    @Mock UserRepository userRepository;
    @Mock StudentRepository studentRepository;
    @Mock CourseSectionRepository courseSectionRepository;
    @Mock EnrollmentRepository enrollmentRepository;
    @Mock MaterialRepository materialRepository;
    @Mock ClassScheduleRepository classScheduleRepository;
    @Mock DropDeadline dropDeadline;
    @Mock AuditService audit;
    @Mock DropNotice dropNotice;
    @Mock WaitlistService waitlist;

    @InjectMocks StudentEnrollmentService service;

    private Student student;
    private CourseSection section;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1);
        student = new Student();
        student.setId(20);
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(studentRepository.findByUserId(1)).thenReturn(Optional.of(student));

        Course course = new Course();
        course.setCourseCode("CS101");
        course.setCourseName("Intro to Programming");
        section = new CourseSection();
        section.setId(5);
        section.setSectionCode("CS101-A");
        section.setCourse(course);
        section.setStatus("ACTIVE");
        section.setCapacity(30);
        course.setId(3);
        Semester fall = new Semester();
        fall.setId(7);
        section.setSemester(fall);
    }

    // ---------- enroll ----------

    @Test
    void enrollCreatesActiveEnrollmentDatedToday() {
        when(courseSectionRepository.findByIdForUpdate(5)).thenReturn(Optional.of(section));
        when(enrollmentRepository.existsByStudentIdAndCourseSectionId(20, 5)).thenReturn(false);
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(inv -> {
            Enrollment e = inv.getArgument(0);
            e.setId(300);
            return e;
        });

        EnrollmentResponse r = service.enroll(EMAIL, enrollRequest(5));

        ArgumentCaptor<Enrollment> captor = ArgumentCaptor.forClass(Enrollment.class);
        verify(enrollmentRepository).save(captor.capture());
        Enrollment saved = captor.getValue();
        assertThat(saved.getStudent()).isSameAs(student);
        assertThat(saved.getCourseSection()).isSameAs(section);
        assertThat(saved.getStatus()).isEqualTo("ACTIVE");
        assertThat(saved.getEnrollmentDate()).isEqualTo(LocalDate.now());

        assertThat(r.getEnrollmentId()).isEqualTo(300);
        assertThat(r.getCourseCode()).isEqualTo("CS101");
        assertThat(r.getCourseName()).isEqualTo("Intro to Programming");
        assertThat(r.getSectionCode()).isEqualTo("CS101-A");
        assertThat(r.getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void enrollTwiceIsAConflict() {
        when(courseSectionRepository.findByIdForUpdate(5)).thenReturn(Optional.of(section));
        when(enrollmentRepository.existsByStudentIdAndCourseSectionId(20, 5)).thenReturn(true);

        assertThatThrownBy(() -> service.enroll(EMAIL, enrollRequest(5)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Already enrolled");
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    void enrollInUnknownSection() {
        when(courseSectionRepository.findByIdForUpdate(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.enroll(EMAIL, enrollRequest(99)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Course section not found");
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    void enrollWithoutStudentProfile() {
        when(studentRepository.findByUserId(1)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.enroll(EMAIL, enrollRequest(5)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No student profile");
    }

    @Test
    void enrollUnknownUser() {
        when(userRepository.findByEmail("ghost@uni.edu")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.enroll("ghost@uni.edu", enrollRequest(5)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("User not found");
    }

    @Test
    void enrollInClosedSectionIsAConflict() {
        section.setStatus("CLOSED");
        when(courseSectionRepository.findByIdForUpdate(5)).thenReturn(Optional.of(section));

        assertThatThrownBy(() -> service.enroll(EMAIL, enrollRequest(5)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not open for enrollment");
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    void enrollInSectionWithNoStatusIsAConflict() {
        section.setStatus(null);
        when(courseSectionRepository.findByIdForUpdate(5)).thenReturn(Optional.of(section));

        assertThatThrownBy(() -> service.enroll(EMAIL, enrollRequest(5)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not open for enrollment");
    }

    @Test
    void sectionStatusIsCaseInsensitive() {
        section.setStatus("active");
        when(courseSectionRepository.findByIdForUpdate(5)).thenReturn(Optional.of(section));
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.enroll(EMAIL, enrollRequest(5)).getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void enrollInFullSectionIsAConflict() {
        section.setCapacity(2);
        when(courseSectionRepository.findByIdForUpdate(5)).thenReturn(Optional.of(section));
        when(enrollmentRepository.countByCourseSectionIdAndStatus(5, "ACTIVE")).thenReturn(2L);

        assertThatThrownBy(() -> service.enroll(EMAIL, enrollRequest(5)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("full");
        verify(enrollmentRepository, never()).save(any());
    }

    @Test
    void enrollTakesTheLastSeat() {
        section.setCapacity(2);
        when(courseSectionRepository.findByIdForUpdate(5)).thenReturn(Optional.of(section));
        when(enrollmentRepository.countByCourseSectionIdAndStatus(5, "ACTIVE")).thenReturn(1L);
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(service.enroll(EMAIL, enrollRequest(5)).getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void sectionWithoutCapacityHasNoLimit() {
        section.setCapacity(null);
        when(courseSectionRepository.findByIdForUpdate(5)).thenReturn(Optional.of(section));
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(inv -> inv.getArgument(0));

        service.enroll(EMAIL, enrollRequest(5));

        verify(enrollmentRepository, never()).countByCourseSectionIdAndStatus(anyInt(), any());
        verify(enrollmentRepository).save(any(Enrollment.class));
    }

    @Test
    void enrollWithoutSectionIdIsBadRequest() {
        assertThatThrownBy(() -> service.enroll(EMAIL, enrollRequest(null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("courseSectionId is required");
    }

    // ---------- getMaterialsForSection ----------

    @Test
    void enrolledStudentSeesSectionMaterials() {
        when(enrollmentRepository.existsByStudentIdAndCourseSectionId(20, 5)).thenReturn(true);
        when(materialRepository.findByCourseSectionId(5)).thenReturn(List.of(
                material(1, "Lecture 1", "PDF"),
                material(2, "Lab video", "VIDEO")));

        List<MaterialResponse> result = service.getMaterialsForSection(EMAIL, 5);

        assertThat(result).extracting(MaterialResponse::getTitle).containsExactly("Lecture 1", "Lab video");
        assertThat(result).extracting(MaterialResponse::getCourseSectionCode).containsOnly("CS101-A");
        assertThat(result.get(1).getMaterialType()).isEqualTo("VIDEO");
    }

    @Test
    void notEnrolledStudentCannotSeeMaterials() {
        when(enrollmentRepository.existsByStudentIdAndCourseSectionId(20, 5)).thenReturn(false);

        assertThatThrownBy(() -> service.getMaterialsForSection(EMAIL, 5))
                .isInstanceOf(SecurityException.class);
        verify(materialRepository, never()).findByCourseSectionId(anyInt());
    }

    @Test
    void sectionWithoutMaterialsReturnsEmptyList() {
        when(enrollmentRepository.existsByStudentIdAndCourseSectionId(20, 5)).thenReturn(true);
        when(materialRepository.findByCourseSectionId(5)).thenReturn(List.of());

        assertThat(service.getMaterialsForSection(EMAIL, 5)).isEmpty();
    }

    // ---------- helpers ----------

    private static EnrollRequest enrollRequest(Integer sectionId) {
        EnrollRequest r = new EnrollRequest();
        r.setCourseSectionId(sectionId);
        return r;
    }

    private Material material(int id, String title, String type) {
        Material m = new Material();
        m.setId(id);
        m.setTitle(title);
        m.setMaterialType(type);
        m.setFileUrl("https://files/" + id);
        m.setCourseSection(section);
        return m;
    }
}
