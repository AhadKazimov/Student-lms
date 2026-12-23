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
    private final com.educationalproject.studentlms.mail.Notifications notifications;

    public SubmissionService(UserRepository userRepository,
                             StudentRepository studentRepository,
                             TeacherRepository teacherRepository,
                             AssessmentRepository assessmentRepository,
                             SubmissionRepository submissionRepository,
                             EnrollmentRepository enrollmentRepository,
                             TeacherCourseSectionRepository teacherCourseSectionRepository,
                             Clock clock,
                             AuditService audit,
                             StoredFileService files,
                             com.educationalproject.studentlms.mail.Notifications notifications) {
        this.notifications = notifications;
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
        String fileUrl = InputValidation.optionalLink(request.getFileUrl(), "fileUrl");
        String textAnswer = InputValidation.optionalText(request.getTextAnswer(), "textAnswer", 100_000);
        var checked = StoredFileService.check(uploads);
        if (fileUrl == null && textAnswer == null && checked.isEmpty()) {
            throw new IllegalArgumentException("A submission needs a file, a fileUrl or a textAnswer");
        }

        Assessment assessment = assessmentRepository.findById(request.getAssessmentId())
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found: " + request.getAssessmentId()));

        Integer sectionId = assessment.getCourseSection().getId();
        assessment.getCourseSection().requireGradesOpen();
        // Someone who left the section can still read it, but not hand work in.
        boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseSectionIdAndStatus(student.getId(), sectionId, "ACTIVE");
        if (!enrolled) {
            throw new SecurityException("You are not enrolled in this course section");
        }

        if (submissionRepository.existsByAssessmentIdAndStudentId(assessment.getId(), student.getId())) {
            boolean gradedWithoutWork = submissionRepository.findByAssessmentIdAndStudentId(assessment.getId(), student.getId())
                    .filter(s -> s.getSubmittedAt() == null).isPresent();
            throw new IllegalStateException(gradedWithoutWork
                    ? "Your teacher has already graded this assessment. Ask them if you still need to hand in work"
                    : "You have already submitted this assessment");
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

    /** What a student sends to replace their work; removeFiles are the ids of attached files to take away. */
    public record ReplaceWork(String textAnswer, String fileUrl, Integer version, java.util.List<Integer> removeFiles) {
    }

    /** Whether the student may still replace this work: until the due date, and only while it is not graded. */
    static boolean replaceable(Submission work, LocalDateTime now) {
        LocalDateTime due = work.getAssessment().getDueDate();
        return work.getSubmittedAt() != null && !"GRADED".equals(work.getStatus()) && (due == null || !now.isAfter(due));
    }

    /**
     * Replaces the student's own work: the answer and link by these, and files taken away or added. It then counts as
     * handed in now, and a grade a teacher is giving to the earlier version is refused (see Versions).
     */
    @Transactional
    public SubmissionResponse replace(String studentEmail, Integer submissionId, ReplaceWork request,
                                      java.util.List<StoredFileService.Upload> uploads) {
        Submission work = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new IllegalArgumentException("Submission not found: " + submissionId));
        Integer userId = userRepository.findByEmail(studentEmail).map(User::getId).orElse(null);
        if (!work.getStudent().getUser().getId().equals(userId)) {
            throw new SecurityException("You can only change your own work");
        }
        var section = work.getAssessment().getCourseSection();
        if (!enrollmentRepository.existsByStudentIdAndCourseSectionIdAndStatus(work.getStudent().getId(), section.getId(), "ACTIVE")) {
            throw new SecurityException("You are not enrolled in this course section");
        }
        section.requireGradesOpen();
        LocalDateTime now = LocalDateTime.now(clock);
        if (!replaceable(work, now)) {
            throw new IllegalStateException("GRADED".equals(work.getStatus())
                    ? "Your work is already graded, so it can no longer be changed"
                    : "The due date has passed, so your work can no longer be changed");
        }
        com.educationalproject.studentlms.util.Versions.check(work.getVersion(), request.version());
        String fileUrl = InputValidation.optionalLink(request.fileUrl(), "fileUrl");
        String textAnswer = InputValidation.optionalText(request.textAnswer(), "textAnswer", 100_000);
        int attached = files.change(work, request.removeFiles() == null ? java.util.List.of() : request.removeFiles(), uploads);
        if (fileUrl == null && textAnswer == null && attached == 0) {
            throw new IllegalArgumentException("A submission needs a file, a fileUrl or a textAnswer");
        }
        work.setFileUrl(fileUrl);
        work.setTextAnswer(textAnswer);
        work.setSubmittedAt(now);
        return toResponse(submissionRepository.saveAndFlush(work));
    }

    /**
     * Grades handed-in work (submissionId), or a student who handed nothing in through the app (assessmentId and
     * studentId), such as for an exam on paper. After that the student can no longer hand work in for it.
     */
    @Transactional
    public SubmissionResponse grade(String teacherEmail, GradeSubmissionRequest request) {
        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + teacherEmail));
        Teacher teacher = teacherRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No teacher profile for this user"));

        boolean withoutWork = request.getSubmissionId() == null && request.getStudentId() != null;
        Submission submission;
        if (withoutWork) {
            InputValidation.requireValue(request.getAssessmentId(), "assessmentId");
            submission = new Submission();
            submission.setAssessment(assessmentRepository.findById(request.getAssessmentId())
                    .orElseThrow(() -> new IllegalArgumentException("Assessment not found: " + request.getAssessmentId())));
        } else {
            InputValidation.requireValue(request.getSubmissionId(), "submissionId");
            submission = submissionRepository.findById(request.getSubmissionId())
                    .orElseThrow(() -> new IllegalArgumentException("Submission not found: " + request.getSubmissionId()));
        }

        Integer sectionId = submission.getAssessment().getCourseSection().getId();
        boolean teachesThisSection = teacherCourseSectionRepository
                .existsByTeacherIdAndCourseSectionId(teacher.getId(), sectionId);
        if (!teachesThisSection) {
            throw new SecurityException("You do not teach this course section");
        }

        submission.getAssessment().getCourseSection().requireGradesOpen();
        if (withoutWork) {
            if (!enrollmentRepository.existsByStudentIdAndCourseSectionIdAndStatus(request.getStudentId(), sectionId, "ACTIVE")) {
                throw new IllegalArgumentException("This student is not active in the section");
            }
            // The student handed something in, or a colleague graded them, since this teacher opened the page.
            if (submissionRepository.existsByAssessmentIdAndStudentId(submission.getAssessment().getId(), request.getStudentId())) {
                throw new com.educationalproject.studentlms.util.StaleVersionException();
            }
            submission.setStudent(studentRepository.getReferenceById(request.getStudentId()));
        } else {
            // Another teacher of the section graded it since this teacher opened it.
            com.educationalproject.studentlms.util.Versions.check(submission.getVersion(), request.getVersion());
        }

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
        submission.setFeedback(InputValidation.optionalText(request.getFeedback(), "feedback", InputValidation.MAX_COMMENT));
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
        // Only the first grade: correcting one sends nothing.
        if (!wasGraded && notifications.on()) {
            var section = submission.getAssessment().getCourseSection();
            String title = submission.getAssessment().getTitle();
            notifications.send(submission.getStudent().getUser(), com.educationalproject.studentlms.mail.EmailKind.WORK_GRADED,
                    "Graded: " + title + " (" + section.getCourse().getCourseCode() + ")",
                    "Your teacher graded \"" + title + "\" in " + GradeSubmissionService.courseName(section) + ". Open the course to see your score.",
                    "/courses/" + sectionId + "?tab=assessments&assessment=" + submission.getAssessment().getId());
        }

        return toResponse(submission);
    }

    /** Takes back a grade given with nothing handed in, so the student can hand work in again. */
    @Transactional
    public void removeGrade(String teacherEmail, Integer submissionId, Integer version) {
        Submission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new IllegalArgumentException("Submission not found: " + submissionId));
        Assessment assessment = submission.getAssessment();
        Integer sectionId = assessment.getCourseSection().getId();
        Integer userId = userRepository.findByEmail(teacherEmail).map(User::getId).orElse(null);
        if (!teacherRepository.findByUserId(userId)
                .filter(t -> teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(t.getId(), sectionId)).isPresent()) {
            throw new SecurityException("You do not teach this course section");
        }
        assessment.getCourseSection().requireGradesOpen();
        com.educationalproject.studentlms.util.Versions.check(submission.getVersion(), version);
        if (submission.getSubmittedAt() != null) {
            throw new IllegalStateException("The student handed work in; change the grade instead of removing it");
        }
        audit.record(event("GRADE_REMOVED", "submission", submission.getId())
                .section(sectionId)
                .student(submission.getStudent())
                .with("assessmentId", assessment.getId())
                .with("assessment", assessment.getTitle())
                .before(values("score", submission.getScore(), "feedback", submission.getFeedback(), "status", submission.getStatus()))
                .after(values("score", null, "feedback", null, "status", null)));
        submissionRepository.delete(submission);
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