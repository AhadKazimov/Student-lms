package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import com.educationalproject.studentlms.dto.ExamResponse;
import com.educationalproject.studentlms.dto.ReviewExamRequest;
import com.educationalproject.studentlms.dto.SubmitExamRequest;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.ExamSubmission;
import com.educationalproject.studentlms.entity.Teacher;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.*;
import com.educationalproject.studentlms.util.InputValidation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.educationalproject.studentlms.service.AuditService.event;

@Service
public class ExamSubmissionService {

    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final ExamSubmissionRepository examRepository;

    private final AuditService audit;
    private final Notifications notifications;
    private final StoredFileService files;

    public ExamSubmissionService(UserRepository userRepository,
                                 TeacherRepository teacherRepository,
                                 CourseSectionRepository courseSectionRepository,
                                 TeacherCourseSectionRepository teacherCourseSectionRepository,
                                 ExamSubmissionRepository examRepository,
                                 AuditService audit,
                                 Notifications notifications,
                                 StoredFileService files) {
        this.files = files;
        this.notifications = notifications;
        this.audit = audit;
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.examRepository = examRepository;
    }

    private Teacher currentTeacher(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        return teacherRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No teacher profile for this user"));
    }

    @Transactional
    public ExamResponse submit(String teacherEmail, SubmitExamRequest request) {
        return submit(teacherEmail, request, List.of());
    }

    /** Sends a paper with its files: all of it is saved, or none. */
    @Transactional
    public ExamResponse submit(String teacherEmail, SubmitExamRequest request, List<StoredFileService.Upload> uploads) {
        Teacher teacher = currentTeacher(teacherEmail);
        InputValidation.requireValue(request.getCourseSectionId(), "courseSectionId");
        CourseSection section = courseSectionRepository.findById(request.getCourseSectionId())
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + request.getCourseSectionId()));

        if (!teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(teacher.getId(), section.getId())) {
            throw new SecurityException("You do not teach this course section");
        }
        String examType = InputValidation.requireText(request.getExamType(), "examType", 30);
        String fileUrl = InputValidation.optionalLink(request.getFileUrl(), "fileUrl");
        List<StoredFileService.Upload> checked = StoredFileService.check(uploads);
        if (fileUrl == null && checked.isEmpty()) {
            throw new IllegalArgumentException("An exam paper needs a file or a fileUrl");
        }

        ExamSubmission exam = new ExamSubmission();
        exam.setCourseSection(section);
        exam.setTeacher(teacher);
        exam.setExamType(examType.toUpperCase());
        exam.setFileUrl(fileUrl);
        exam.setStatus(ExamSubmission.ExamStatus.PENDING);
        ExamSubmission saved = examRepository.save(exam);
        files.store(checked, f -> f.setExam(saved));
        notifications.sendToStaff(EmailKind.EXAM_TO_REVIEW, "Exam paper to review: " + section.getCourse().getCourseCode(),
                teacher.getUser().getFirstName() + " " + teacher.getUser().getLastName() + " sent a " + saved.getExamType()
                        + " exam paper for " + GradeSubmissionService.courseName(section) + ". Please approve or reject it.",
                "/admin/exams", "exam:" + saved.getId(), null);
        return withFiles(List.of(saved)).get(0);
    }

    @Transactional(readOnly = true)
    public List<ExamResponse> myExams(String teacherEmail) {
        Teacher teacher = currentTeacher(teacherEmail);
        return withFiles(examRepository.findByTeacherId(teacher.getId()));
    }

    @Transactional(readOnly = true)
    public List<ExamResponse> listForAdmin(String status) {
        List<ExamSubmission> exams;
        if (status == null || status.isBlank()) {
            exams = examRepository.findAll();
        } else {
            ExamSubmission.ExamStatus parsed;
            try {
                parsed = ExamSubmission.ExamStatus.valueOf(status.strip().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("status must be one of PENDING, APPROVED, REJECTED");
            }
            exams = examRepository.findByStatus(parsed);
        }
        return withFiles(exams);
    }

    @Transactional
    public ExamResponse review(Integer examId, ReviewExamRequest request) {
        ExamSubmission exam = examRepository.findById(examId)
                .orElseThrow(() -> new IllegalArgumentException("Exam submission not found: " + examId));

        if (exam.getStatus() != ExamSubmission.ExamStatus.PENDING) {
            throw new IllegalStateException("This exam was already " + exam.getStatus());
        }

        ExamSubmission.ExamStatus decision;
        try {
            decision = ExamSubmission.ExamStatus.valueOf(request.getDecision().toUpperCase());
        } catch (Exception e) {
            throw new IllegalArgumentException("decision must be APPROVED or REJECTED");
        }
        if (decision == ExamSubmission.ExamStatus.PENDING) {
            throw new IllegalArgumentException("decision must be APPROVED or REJECTED");
        }
        if (decision == ExamSubmission.ExamStatus.REJECTED
                && (request.getComment() == null || request.getComment().isBlank())) {
            throw new IllegalArgumentException("A comment is required when rejecting an exam");
        }

        exam.setStatus(decision);
        exam.setAdminComment(InputValidation.optionalText(request.getComment(), "comment", InputValidation.MAX_COMMENT));
        exam = examRepository.save(exam);
        audit.record(event(decision == ExamSubmission.ExamStatus.APPROVED ? "EXAM_APPROVED" : "EXAM_REJECTED",
                "exam_submission", exam.getId())
                .section(exam.getCourseSection().getId())
                .teacher(exam.getTeacher())
                .reason(request.getComment() == null || request.getComment().isBlank() ? null
                        : request.getComment().length() > 500 ? request.getComment().substring(0, 500) : request.getComment())
                .with("examType", exam.getExamType()));
        boolean approved = decision == ExamSubmission.ExamStatus.APPROVED;
        String what = "Your " + exam.getExamType() + " exam paper for " + GradeSubmissionService.courseName(exam.getCourseSection());
        notifications.send(exam.getTeacher().getUser(), EmailKind.EXAM_REVIEWED,
                "Exam paper " + (approved ? "approved" : "rejected") + ": " + exam.getCourseSection().getCourse().getCourseCode(),
                what + (approved ? " was approved." : " was rejected. The administrator's comment is on the Exams page."),
                "/exams");
        return withFiles(List.of(exam)).get(0);
    }

    private List<ExamResponse> withFiles(List<ExamSubmission> exams) {
        var byExam = files.ofExams(exams.stream().map(ExamSubmission::getId).toList());
        return exams.stream().map(e -> {
            ExamResponse response = toResponse(e);
            response.setFiles(byExam.getOrDefault(e.getId(), List.of()));
            return response;
        }).toList();
    }

    private ExamResponse toResponse(ExamSubmission e) {
        ExamResponse r = new ExamResponse();
        r.setExamId(e.getId());
        r.setCourseSectionId(e.getCourseSection().getId());
        r.setCourseCode(e.getCourseSection().getCourse().getCourseCode());
        r.setTeacherId(e.getTeacher().getId());
        r.setExamType(e.getExamType());
        r.setFileUrl(e.getFileUrl());
        r.setStatus(e.getStatus().name());
        r.setAdminComment(e.getAdminComment());
        return r;
    }
}