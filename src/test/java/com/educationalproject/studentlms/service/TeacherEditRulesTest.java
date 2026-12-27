package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.CreateAssessmentRequest;
import com.educationalproject.studentlms.dto.UpdateAssessmentRequest;
import com.educationalproject.studentlms.dto.UpdateMaterialRequest;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Material;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.AssessmentRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.MaterialRepository;
import com.educationalproject.studentlms.repository.SubmissionRepository;
import com.educationalproject.studentlms.repository.TeacherCourseSectionRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The 100% weight cap and the edit/delete rules for assessments and materials. */
@ExtendWith(MockitoExtension.class)
class TeacherEditRulesTest {

    final AuditService audit = org.mockito.Mockito.mock(AuditService.class);

    private static final String EMAIL = "nigar@uni.edu";

    @Mock StoredFileService storedFiles;
    @Mock UserRepository userRepository;
    @Mock TeacherRepository teacherRepository;
    @Mock CourseSectionRepository courseSectionRepository;
    @Mock TeacherCourseSectionRepository teacherCourseSectionRepository;
    @Mock AssessmentRepository assessmentRepository;
    @Mock SubmissionRepository submissionRepository;
    @Mock MaterialRepository materialRepository;
    @Mock TeacherAccess teacherAccess;

    AssessmentService assessments;
    MaterialService materials;
    CourseSection section;
    Assessment midterm;

    @BeforeEach
    void setUp() {
        assessments = new AssessmentService(userRepository, teacherRepository, courseSectionRepository,
                teacherCourseSectionRepository, assessmentRepository, submissionRepository, teacherAccess, audit,
                org.mockito.Mockito.mock(com.educationalproject.studentlms.mail.Notifications.class),
                org.mockito.Mockito.mock(com.educationalproject.studentlms.repository.ExamRetakeRepository.class));
        materials = new MaterialService(materialRepository, userRepository, teacherRepository, courseSectionRepository,
                teacherCourseSectionRepository, teacherAccess, storedFiles);

        User user = new User();
        user.setId(1);
        Teacher teacher = new Teacher();
        teacher.setId(100);
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(teacherRepository.findByUserId(1)).thenReturn(Optional.of(teacher));
        section = new CourseSection();
        section.setId(5);
        section.setSectionCode("A");
        section.setCourse(new com.educationalproject.studentlms.entity.Course());
        lenient().when(courseSectionRepository.findById(5)).thenReturn(Optional.of(section));
        lenient().when(teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(100, 5)).thenReturn(true);

        midterm = assessment(1, "Midterm", "30");
        lenient().when(assessmentRepository.findById(1)).thenReturn(Optional.of(midterm));
        lenient().when(assessmentRepository.findByCourseSectionId(5))
                .thenReturn(List.of(midterm, assessment(2, "Final", "40"), assessment(3, "Quiz", "15")));
        lenient().when(assessmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    // ---------- weight cap ----------

    @Test
    void createWithinTheFreeWeightWorks() {
        assertThat(assessments.createAssessment(EMAIL, create("15")).getWeight()).isEqualByComparingTo("15");
    }

    @Test
    void createPastHundredIsRefusedWithTheWeightLeft() {
        assertThatThrownBy(() -> assessments.createAssessment(EMAIL, create("20")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Weights in this section would add up to 105%; only 15% is left");
        verify(assessmentRepository, never()).save(any());
    }

    @Test
    void editingCountsTheOtherAssessmentsOnly() {
        // 40 + 15 others, so the midterm may grow from 30 to 45 but not to 46.
        assertThat(assessments.updateAssessment(EMAIL, 1, update("45", "100")).getWeight()).isEqualByComparingTo("45");
        assertThatThrownBy(() -> assessments.updateAssessment(EMAIL, 1, update("46", "100")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Weights in this section would add up to 101%; only 45% is left");
    }

    // ---------- edit ----------

    @Test
    void editReplacesTheDetails() {
        UpdateAssessmentRequest r = update("30", "50");
        r.setTitle("  Midterm exam ");
        r.setType("quiz");
        r.setDueDate("2026-10-20T23:59");

        assessments.updateAssessment(EMAIL, 1, r);

        assertThat(midterm.getTitle()).isEqualTo("Midterm exam");
        assertThat(midterm.getType()).isEqualTo(Assessment.AssessmentType.QUIZ);
        assertThat(midterm.getMaxPoints()).isEqualByComparingTo("50");
        assertThat(midterm.getDueDate()).isEqualTo(LocalDateTime.of(2026, 10, 20, 23, 59));
    }

    @Test
    void editWithoutDueDateClearsIt() {
        midterm.setDueDate(LocalDateTime.of(2026, 10, 1, 0, 0));

        assessments.updateAssessment(EMAIL, 1, update("30", "100"));

        assertThat(midterm.getDueDate()).isNull();
    }

    @Test
    void maxPointsCannotDropBelowAGivenScore() {
        when(submissionRepository.findHighestScore(1)).thenReturn(new BigDecimal("87.00"));

        assertThatThrownBy(() -> assessments.updateAssessment(EMAIL, 1, update("30", "80")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("maxPoints cannot be below a score already given (87)");
        assertThat(assessments.updateAssessment(EMAIL, 1, update("30", "87")).getMaxPoints()).isEqualByComparingTo("87");
    }

    @Test
    void editOfSomeoneElsesSectionIsForbidden() {
        doThrow(new SecurityException("You do not teach this course section")).when(teacherAccess).requireTeaches(EMAIL, 5);

        assertThatThrownBy(() -> assessments.updateAssessment(EMAIL, 1, update("30", "100")))
                .isInstanceOf(SecurityException.class);
        verify(assessmentRepository, never()).save(any());
    }

    @Test
    void editOfUnknownAssessmentIsBadRequest() {
        assertThatThrownBy(() -> assessments.updateAssessment(EMAIL, 99, update("30", "100")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Assessment not found: 99");
    }

    // ---------- delete ----------

    @Test
    void deleteWorksWhileNobodySubmitted() {
        assessments.deleteAssessment(EMAIL, 1);

        verify(assessmentRepository).delete(midterm);
    }

    @Test
    void deleteIsRefusedOnceWorkWasSubmitted() {
        when(submissionRepository.existsByAssessmentId(1)).thenReturn(true);

        assertThatThrownBy(() -> assessments.deleteAssessment(EMAIL, 1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Students have already submitted work for this assessment; it cannot be deleted");
        verify(assessmentRepository, never()).delete(any());
    }

    // ---------- materials ----------

    @Test
    void materialEditAndDelete() {
        Material m = new Material();
        m.setId(8);
        m.setCourseSection(section);
        m.setTitle("Old");
        when(materialRepository.findById(8)).thenReturn(Optional.of(m));
        UpdateMaterialRequest r = new UpdateMaterialRequest();
        r.setTitle(" Week 1 slides ");
        r.setFileUrl("https://x.test/w1.pdf");
        r.setMaterialType("  ");
        r.setVersion(0);

        assertThat(materials.updateMaterial(EMAIL, 8, r).getTitle()).isEqualTo("Week 1 slides");
        assertThat(m.getMaterialType()).isNull();
        verify(materialRepository).save(m);

        materials.deleteMaterial(EMAIL, 8);
        verify(materialRepository).delete(m);
    }

    @Test
    void materialEditNeedsATitle() {
        Material m = new Material();
        m.setCourseSection(section);
        when(materialRepository.findById(8)).thenReturn(Optional.of(m));

        UpdateMaterialRequest noTitle = new UpdateMaterialRequest();
        noTitle.setVersion(0);
        assertThatThrownBy(() -> materials.updateMaterial(EMAIL, 8, noTitle))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("title is required");
        verify(materialRepository, never()).save(any());
    }

    // ---------- helpers ----------

    private Assessment assessment(int id, String title, String weight) {
        Assessment a = new Assessment();
        a.setId(id);
        a.setTitle(title);
        a.setCourseSection(section);
        a.setType(Assessment.AssessmentType.MIDTERM);
        a.setMaxPoints(new BigDecimal("100"));
        a.setWeight(new BigDecimal(weight));
        return a;
    }

    private static CreateAssessmentRequest create(String weight) {
        CreateAssessmentRequest r = new CreateAssessmentRequest();
        r.setCourseSectionId(5);
        r.setTitle("Project");
        r.setType("PROJECT");
        r.setMaxPoints(new BigDecimal("50"));
        r.setWeight(new BigDecimal(weight));
        return r;
    }

    private static UpdateAssessmentRequest update(String weight, String maxPoints) {
        UpdateAssessmentRequest r = new UpdateAssessmentRequest();
        r.setTitle("Midterm");
        r.setType("MIDTERM");
        r.setMaxPoints(new BigDecimal(maxPoints));
        r.setWeight(new BigDecimal(weight));
        r.setVersion(0);
        return r;
    }
}
