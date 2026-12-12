package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.GradeSubmissionViews.GradesSubmitted;
import com.educationalproject.studentlms.service.GradeSubmissionService;
import com.educationalproject.studentlms.dto.AssessmentResponse;
import com.educationalproject.studentlms.dto.MaterialResponse;
import com.educationalproject.studentlms.dto.TeacherViews.AssessmentSubmissions;
import com.educationalproject.studentlms.dto.TeacherViews.ClassGrade;
import com.educationalproject.studentlms.dto.TeacherViews.ClassMeeting;
import com.educationalproject.studentlms.dto.TeacherViews.MyRatings;
import com.educationalproject.studentlms.dto.TeacherViews.MySection;
import com.educationalproject.studentlms.dto.TeacherViews.SectionAssessments;
import com.educationalproject.studentlms.dto.TeacherViews.Student;
import com.educationalproject.studentlms.dto.UpdateAssessmentRequest;
import com.educationalproject.studentlms.dto.UpdateMaterialRequest;
import com.educationalproject.studentlms.service.AssessmentService;
import com.educationalproject.studentlms.service.GradeCalculationService;
import com.educationalproject.studentlms.service.MaterialService;
import com.educationalproject.studentlms.service.TeacherWorkspaceService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Teacher reads, edits and whole-class actions. Every call checks that the teacher teaches the section. */
@RestController
@RequestMapping("/api/teacher")
public class TeacherWorkspaceController {

    private final TeacherWorkspaceService workspace;
    private final AssessmentService assessmentService;
    private final MaterialService materialService;
    private final GradeCalculationService gradeCalculationService;
    private final GradeSubmissionService gradeSubmissionService;

    public TeacherWorkspaceController(TeacherWorkspaceService workspace, AssessmentService assessmentService,
                                      MaterialService materialService, GradeCalculationService gradeCalculationService,
                                      GradeSubmissionService gradeSubmissionService) {
        this.workspace = workspace;
        this.gradeSubmissionService = gradeSubmissionService;
        this.assessmentService = assessmentService;
        this.materialService = materialService;
        this.gradeCalculationService = gradeCalculationService;
    }

    @GetMapping("/sections")
    public List<MySection> sections(Authentication auth) {
        return workspace.mySections(auth.getName());
    }

    @GetMapping("/sections/{id}/students")
    public List<Student> students(@PathVariable Integer id, Authentication auth) {
        return workspace.students(auth.getName(), id);
    }

    @GetMapping("/sections/{id}/assessments")
    public SectionAssessments assessments(@PathVariable Integer id, Authentication auth) {
        return workspace.assessments(auth.getName(), id);
    }

    @GetMapping("/sections/{id}/materials")
    public List<MaterialResponse> materials(@PathVariable Integer id, Authentication auth) {
        return materialService.sectionMaterials(auth.getName(), id);
    }

    /** Works out and saves the final grade of every active student in the section. */
    @PostMapping("/sections/{id}/calculate-grades")
    public List<ClassGrade> calculateGrades(@PathVariable Integer id, Authentication auth) {
        return gradeCalculationService.teacherCalculateAll(auth.getName(), id);
    }

    /** Calculates and submits the final grades, which locks the section until an admin reopens it. */
    @PostMapping("/sections/{id}/submit-grades")
    public GradesSubmitted submitGrades(@PathVariable Integer id, Authentication auth) {
        return gradeSubmissionService.submit(auth.getName(), id);
    }

    @GetMapping("/assessments/{id}/submissions")
    public AssessmentSubmissions submissions(@PathVariable Integer id, Authentication auth) {
        return workspace.submissions(auth.getName(), id);
    }

    @PutMapping("/assessments/{id}")
    public AssessmentResponse updateAssessment(@PathVariable Integer id, @RequestBody UpdateAssessmentRequest request,
                                               Authentication auth) {
        return assessmentService.updateAssessment(auth.getName(), id, request);
    }

    @DeleteMapping("/assessments/{id}")
    public Map<String, String> deleteAssessment(@PathVariable Integer id, Authentication auth) {
        assessmentService.deleteAssessment(auth.getName(), id);
        return Map.of("message", "Assessment deleted");
    }

    @PutMapping("/materials/{id}")
    public MaterialResponse updateMaterial(@PathVariable Integer id, @RequestBody UpdateMaterialRequest request,
                                           Authentication auth) {
        return materialService.updateMaterial(auth.getName(), id, request);
    }

    @DeleteMapping("/materials/{id}")
    public Map<String, String> deleteMaterial(@PathVariable Integer id, Authentication auth) {
        materialService.deleteMaterial(auth.getName(), id);
        return Map.of("message", "Material deleted");
    }

    /** The attendance list for one class meeting (scheduleId on a date). */
    @GetMapping("/attendance")
    public ClassMeeting attendance(@RequestParam(required = false) Integer scheduleId,
                                   @RequestParam(required = false) String date, Authentication auth) {
        return workspace.classMeeting(auth.getName(), scheduleId, date);
    }

    /** The teacher's ratings from students (anonymous). */
    @GetMapping("/feedback")
    public MyRatings feedback(Authentication auth) {
        return workspace.myRatings(auth.getName());
    }
}
