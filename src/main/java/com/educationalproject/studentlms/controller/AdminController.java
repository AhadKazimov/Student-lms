package com.educationalproject.studentlms.controller;

import com.educationalproject.studentlms.dto.StudentDetailResponse;
import com.educationalproject.studentlms.dto.StudentResponse;
import com.educationalproject.studentlms.dto.TeacherFeedbackResponse;
import com.educationalproject.studentlms.dto.TeacherResponse;
import com.educationalproject.studentlms.dto.TranscriptResponse;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.TeacherRepository;
import com.educationalproject.studentlms.service.TeacherFeedbackService;
import com.educationalproject.studentlms.service.TranscriptService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;
    private final TranscriptService transcriptService;
    private final TeacherFeedbackService teacherFeedbackService;
    private final java.time.Clock clock;
    private final String universityName;
    private final com.educationalproject.studentlms.service.StudentStatusService statuses;
    private final com.educationalproject.studentlms.service.GraduationService graduation;

    public AdminController(StudentRepository studentRepository,
                           TeacherRepository teacherRepository,
                           TranscriptService transcriptService,
                           TeacherFeedbackService teacherFeedbackService,
                           java.time.Clock clock,
                           com.educationalproject.studentlms.service.StudentStatusService statuses,
                           com.educationalproject.studentlms.service.GraduationService graduation,
                           @org.springframework.beans.factory.annotation.Value("${app.university.name:}") String universityName) {
        this.universityName = universityName;
        this.graduation = graduation;
        this.statuses = statuses;
        this.clock = clock;
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
        this.transcriptService = transcriptService;
        this.teacherFeedbackService = teacherFeedbackService;
    }

    @GetMapping("/students")
    public ResponseEntity<List<StudentResponse>> getAllStudents() {
        List<StudentResponse> students = studentRepository.findAll().stream()
                .map(this::toStudentResponse)
                .toList();
        return ResponseEntity.ok(students);
    }

    /** Students who have passed everything in their study plan and are still active. */
    @GetMapping("/students/ready-to-graduate")
    public com.educationalproject.studentlms.dto.PageView<com.educationalproject.studentlms.dto.AdminViews.GraduateView>
            readyToGraduate(@RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return graduation.ready(page, size);
    }

    @GetMapping("/students/{id}")
    public ResponseEntity<StudentDetailResponse> getStudentById(@PathVariable Integer id) {
        Student student = studentRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Student not found: " + id));
        return ResponseEntity.ok(toStudentDetailResponse(student));
    }

    /** On leave, graduated, withdrawn or active again: see StudentStatusService. */
    @PostMapping("/students/{id}/status")
    public ResponseEntity<StudentDetailResponse> changeStatus(@PathVariable Integer id,
            @RequestBody com.educationalproject.studentlms.dto.StudentStatusRequest request) {
        statuses.change(id, request.status());
        return getStudentById(id);
    }

    @GetMapping("/students/{id}/transcript")
    public ResponseEntity<TranscriptResponse> getStudentTranscript(@PathVariable Integer id) {
        return ResponseEntity.ok(transcriptService.getTranscriptById(id));
    }

    @GetMapping("/teachers")
    public ResponseEntity<List<TeacherResponse>> getAllTeachers() {
        // A teacher record stays when its account moves to another role; only current teachers are listed.
        List<TeacherResponse> teachers = teacherRepository.findAll().stream()
                .filter(t -> t.getUser().getRole() == com.educationalproject.studentlms.entity.User.Role.TEACHER)
                .map(this::toTeacherResponse)
                .toList();
        return ResponseEntity.ok(teachers);
    }

    @GetMapping("/teachers/{id}/feedback")
    public ResponseEntity<List<TeacherFeedbackResponse>> getTeacherFeedback(@PathVariable Integer id) {
        return ResponseEntity.ok(teacherFeedbackService.getFeedbackForTeacher(id));
    }

    private StudentResponse toStudentResponse(Student student) {
        StudentResponse response = new StudentResponse();
        response.setStudentId(student.getId());
        response.setFirstName(student.getUser().getFirstName());
        response.setLastName(student.getUser().getLastName());
        response.setEmail(student.getUser().getEmail());
        response.setSpecializationName(student.getSpecialization().getName());
        response.setAdmissionYear(student.getAdmissionYear());
        return response;
    }

    private StudentDetailResponse toStudentDetailResponse(Student student) {
        StudentDetailResponse response = new StudentDetailResponse();
        response.setStudentId(student.getId());
        response.setFirstName(student.getUser().getFirstName());
        response.setLastName(student.getUser().getLastName());
        response.setEmail(student.getUser().getEmail());
        response.setUniversityNumber(student.getUser().getUniversityNumber());
        response.setSpecializationName(student.getSpecialization().getName());
        response.setDepartmentName(student.getSpecialization().getDepartment().getName());
        response.setAdmissionYear(student.getAdmissionYear());
        response.setYearOfStudy(student.yearOfStudy(java.time.LocalDate.now(clock)));
        response.setCurrentGpa(student.getCurrentGpa());
        response.setStatus(com.educationalproject.studentlms.entity.StudentStatus.of(student.getStatus()).name());
        response.setGraduationYear(student.getGraduationYear());
        response.setStudentAccount(student.getUser().getRole() == com.educationalproject.studentlms.entity.User.Role.STUDENT);
        response.setUniversityName(universityName.isBlank() ? null : universityName.trim());
        return response;
    }

    private TeacherResponse toTeacherResponse(Teacher teacher) {
        TeacherResponse response = new TeacherResponse();
        response.setTeacherId(teacher.getId());
        response.setFirstName(teacher.getUser().getFirstName());
        response.setLastName(teacher.getUser().getLastName());
        response.setEmail(teacher.getUser().getEmail());
        response.setDepartmentName(teacher.getDepartment().getName());
        response.setSpecializationName(teacher.getSpecialization() != null ? teacher.getSpecialization().getName() : null);
        response.setAcademicTitle(teacher.getAcademicTitle());
        response.setOfficeNumber(teacher.getOfficeNumber());
        return response;
    }
}