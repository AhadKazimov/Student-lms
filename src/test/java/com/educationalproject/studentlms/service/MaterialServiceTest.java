package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.MaterialRequest;
import com.educationalproject.studentlms.dto.MaterialResponse;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Material;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.MaterialRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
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

@ExtendWith(MockitoExtension.class)
class MaterialServiceTest {

    private static final String EMAIL = "teacher@uni.edu";

    @Mock StoredFileService storedFiles;
    @Mock MaterialRepository materialRepository;
    @Mock UserRepository userRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock CourseSectionRepository courseSectionRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;

    @InjectMocks MaterialService service;

    private Teacher teacher;
    private CourseSection section;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1);
        teacher = new Teacher();
        teacher.setId(100);
        section = new CourseSection();
        section.setId(5);
        section.setSectionCode("CS101-A");
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(teacherRepository.findByUserId(1)).thenReturn(Optional.of(teacher));
        lenient().when(courseSectionRepository.findById(5)).thenReturn(Optional.of(section));
        lenient().when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(true);
        lenient().when(materialRepository.save(any(Material.class))).thenAnswer(inv -> {
            Material m = inv.getArgument(0);
            m.setId(60);
            return m;
        });
    }

    @Test
    void teacherPostsMaterial() {
        MaterialResponse r = service.postMaterial(EMAIL, request("  Lecture 1 slides ", "https://files/l1.pdf", "PDF"));

        ArgumentCaptor<Material> captor = ArgumentCaptor.forClass(Material.class);
        verify(materialRepository).save(captor.capture());
        assertThat(captor.getValue().getTeacher()).isSameAs(teacher);
        assertThat(captor.getValue().getCourseSection()).isSameAs(section);

        assertThat(r.getMaterialId()).isEqualTo(60);
        assertThat(r.getTitle()).isEqualTo("Lecture 1 slides");
        assertThat(r.getFileUrl()).isEqualTo("https://files/l1.pdf");
        assertThat(r.getMaterialType()).isEqualTo("PDF");
        assertThat(r.getCourseSectionCode()).isEqualTo("CS101-A");
    }

    @Test
    void fileAndTypeAreOptional() {
        MaterialResponse r = service.postMaterial(EMAIL, request("Reading list", "  ", null));

        assertThat(r.getFileUrl()).isNull();
        assertThat(r.getMaterialType()).isNull();
    }

    @Test
    void missingTitleIsBadRequest() {
        assertThatThrownBy(() -> service.postMaterial(EMAIL, request(" ", "https://f", "PDF")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("title is required");
        verify(materialRepository, never()).save(any());
    }

    @Test
    void tooLongTitleIsBadRequest() {
        assertThatThrownBy(() -> service.postMaterial(EMAIL, request("t".repeat(201), null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("title must be at most 200 characters");
    }

    @Test
    void tooLongFileUrlIsBadRequest() {
        assertThatThrownBy(() -> service.postMaterial(EMAIL, request("T", "https://" + "x".repeat(500), null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("fileUrl must be at most 500 characters");
    }

    @Test
    void missingSectionIdIsBadRequest() {
        MaterialRequest r = request("T", null, null);
        r.setCourseSectionId(null);

        assertThatThrownBy(() -> service.postMaterial(EMAIL, r))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("courseSectionId is required");
    }

    @Test
    void unknownSectionIsBadRequest() {
        when(courseSectionRepository.findById(5)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.postMaterial(EMAIL, request("T", null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Course section not found");
    }

    @Test
    void teacherWhoDoesNotTeachSectionIsForbidden() {
        when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(false);

        assertThatThrownBy(() -> service.postMaterial(EMAIL, request("T", null, null)))
                .isInstanceOf(SecurityException.class);
        verify(materialRepository, never()).save(any());
    }

    private static MaterialRequest request(String title, String fileUrl, String type) {
        MaterialRequest r = new MaterialRequest();
        r.setCourseSectionId(5);
        r.setTitle(title);
        r.setFileUrl(fileUrl);
        r.setMaterialType(type);
        return r;
    }
}
