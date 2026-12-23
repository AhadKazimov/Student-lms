package com.educationalproject.studentlms.service;

import java.time.LocalDateTime;
import java.time.Clock;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.dto.GradeSubmissionRequest;
import com.educationalproject.studentlms.dto.SubmissionResponse;
import com.educationalproject.studentlms.dto.SubmitAssignmentRequest;
import com.educationalproject.studentlms.entity.*;
import com.educationalproject.studentlms.repository.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import org.springframework.transaction.annotation.Transactional;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

@Service
public class SubmissionService {

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;
    private final AssessmentRepository assessmentRepository;
    private final SubmissionRepository submissionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final Clock clock;

    private final AuditService audit;
    private final StoredFileService files;

    public SubmissionService(UserRepository userRepository,
                             StudentRepository studentRepository,
                             TeacherRepository teacherRepository,
                             AssessmentRepository assessmentRepository,
                             SubmissionRepository submissionRepository,
                             EnrollmentRepository enrollmentRepository,
                             TeacherCourseSectionRepository teacherCourseSectionRepository,
                             Clock clock,
                             AuditService audit,
                             StoredFileService files) {
        this.files = files;
        this.audit = audit;
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
        this.assessmentRepository = assessmentRepository;
        this.submissionRepository = submissionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.clock = clock;
    }

    @Transactional
    public SubmissionResponse submit(String studentEmail, SubmitAssignmentRequest request) {
        return submit(studentEmail, request, java.util.List.of());
    }

    /** Hands in the work with its files: all of it is saved, or none. */
    @Transactional
    public SubmissionResponse submit(String studentEmail, SubmitAssignmentRequest request,
                                     java.util.List<StoredFileService.Upload> uploads) {
        User user = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));
        Student student = studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));

        InputValidation.requireValue(request.getAssessmentId(), "assessmentId");
        String fileUrl = InputValidation.optionalText(request.getFileUrl(), "fileUrl", 500);
        String textAnswer = InputValidation.optionalText(request.getTextAnswer(), "textAnswer", 100_000);
        var checked = StoredFileService.check(uploads);
        if (fileUrl == null && textAnswer == null && checked.isEmpty()) {
            throw new IllegalArgumentException("A submission needs a file, a fileUrl or a textAnswer");
        }

        Assessment assessment = assessmentRepository.findById(request.getAssessmentId())
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found: " + request.getAssessmentId()));

        Integer sectionId = assessment.getCourseSection().getId();
        assessment.getCourseSection().requireGradesOpen();
        boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseSectionId(student.getId(), sectionId);
        if (!enrolled) {
            throw new SecurityException("You are not enrolled in this course section");
        }

        if (submissionRepository.existsByAssessmentIdAndStudentId(assessment.getId(), student.getId())) {
            throw new IllegalStateException("You have already submitted this assessment");
        }

        Submission submission = new Submission();
        submission.setAssessment(assessment);
        submission.setStudent(student);
        submission.setFileUrl(fileUrl);
        submission.setTextAnswer(textAnswer);
        submission.setSubmittedAt(LocalDateTime.now(clock));
        submission.setStatus("SUBMITTED");
        submission = submissionRepository.save(submission);
        if (!checked.isEmpty()) {
            Submission saved = submission;
            files.store(checked, f -> f.setSubmission(saved));
        }

        return toResponse(submission);
    }

    @Transactional
    public SubmissionResponse grade(String teacherEmail, GradeSubmissionRequest request) {
        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + teacherEmail));
        Teacher teacher = teacherRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No teacher profile for this user"));

        InputValidation.requireValue(request.getSubmissionId(), "submissionId");
        Submission submission = submissionRepository.findById(request.getSubmissionId())
                .orElseThrow(() -> new IllegalArgumentException("Submission not found: " + request.getSubmissionId()));

        Integer sectionId = submission.getAssessment().getCourseSection().getId();
        boolean teachesThisSection = teacherCourseSectionRepository
                .existsByTeacherIdAndCourseSectionId(teacher.getId(), sectionId);
        if (!teachesThisSection) {
            throw new SecurityException("You do not teach this course section");
        }

        submission.getAssessment().getCourseSection().requireGradesOpen();
        // Another teacher of the section graded it since this teacher opened it.
        com.educationalproject.studentlms.util.Versions.check(submission.getVersion(), request.getVersion());

        BigDecimal score = request.getScore();
        BigDecimal maxPoints = submission.getAssessment().getMaxPoints();
        if (score == null) {
            throw new IllegalArgumentException("score is required");
        }
        if (score.signum() < 0) {
            throw new IllegalArgumentException("score cannot be negative");
        }
        if (maxPoints != null && score.compareTo(maxPoints) > 0) {
            throw new IllegalArgumentException("score cannot exceed the assessment's max points (" + maxPoints + ")");
        }

        var before = values("score", submission.getScore(), "feedback", submission.getFeedback(),
                "status", submission.getStatus());
        boolean wasGraded = "GRADED".equals(submission.getStatus());
        submission.setScore(score);
        submission.setFeedback(request.getFeedback());
        submission.setStatus("GRADED");
        submission = submissionRepository.save(submission);
        // Write it now, so the reply carries the new version: the grading screen stays open for further changes.
        submissionRepository.flush();

        var after = values("score", submission.getScore(), "feedback", submission.getFeedback(),
                "status", submission.getStatus());
        if (AuditService.differs(before, after)) {
            audit.record(event(wasGraded ? "GRADE_CHANGED" : "GRADE_GIVEN", "submission", submission.getId())
                    .section(sectionId)
                    .student(submission.getStudent())
                    .with("assessmentId", submission.getAssessment().getId())
                    .with("assessment", submission.getAssessment().getTitle())
                    .before(before).after(after));
        }

        return toResponse(submission);
    }

    private SubmissionResponse toResponse(Submission submission) {
        SubmissionResponse response = new SubmissionResponse();
        response.setSubmissionId(submission.getId());
        response.setAssessmentTitle(submission.getAssessment().getTitle());
        response.setStatus(submission.getStatus());
        response.setScore(submission.getScore());
        response.setFeedback(submission.getFeedback());
        response.setVersion(submission.getVersion());

        LocalDateTime submittedAt = submission.getSubmittedAt();
        LocalDateTime dueDate = submission.getAssessment().getDueDate();
        response.setSubmittedAt(submittedAt);
        response.setDueDate(dueDate);
        response.setLate(submittedAt != null && dueDate != null && submittedAt.isAfter(dueDate));
        return response;
    }
}