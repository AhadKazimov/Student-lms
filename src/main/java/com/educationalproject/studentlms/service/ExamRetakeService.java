package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.ExamRetakeViews.AllowRetakeRequest;
import com.educationalproject.studentlms.dto.ExamRetakeViews.RetakeView;
import com.educationalproject.studentlms.dto.FinalGradeResponse;
import com.educationalproject.studentlms.entity.Assessment;
import com.educationalproject.studentlms.entity.CourseSection;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.ExamRetake;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.StudentStatus;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.mail.EmailKind;
import com.educationalproject.studentlms.mail.Notifications;
import com.educationalproject.studentlms.repository.AssessmentRepository;
import com.educationalproject.studentlms.repository.CourseSectionRepository;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.ExamRetakeRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import com.educationalproject.studentlms.util.InputValidation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

/**
 * Taking only the final exam of a failed course again. Staff allow it once per enrollment, after the final grades are
 * submitted; the teacher enters the score, and the final grade follows from it while the section stays locked.
 * The better of the two exam scores counts (see GradeCalculationService).
 */
@Service
public class ExamRetakeService {

    private static final BigDecimal PASS = BigDecimal.valueOf(60);

    private final ExamRetakeRepository retakes;
    private final EnrollmentRepository enrollments;
    private final CourseSectionRepository sections;
    private final AssessmentRepository assessments;
    private final StudentRepository students;
    private final UserRepository users;
    private final TeacherAccess teacherAccess;
    private final GradeCalculationService grades;
    private final TranscriptService transcripts;
    private final AuditService audit;
    private final Notifications notifications;
    private final Clock clock;

    public ExamRetakeService(ExamRetakeRepository retakes, EnrollmentRepository enrollments, CourseSectionRepository sections,
                             AssessmentRepository assessments, StudentRepository students, UserRepository users,
                             TeacherAccess teacherAccess, GradeCalculationService grades, TranscriptService transcripts,
                             AuditService audit, Notifications notifications, Clock clock) {
        this.retakes = retakes;
        this.enrollments = enrollments;
        this.sections = sections;
        this.assessments = assessments;
        this.students = students;
        this.users = users;
        this.teacherAccess = teacherAccess;
        this.grades = grades;
        this.transcripts = transcripts;
        this.audit = audit;
        this.notifications = notifications;
        this.clock = clock;
    }

    // ---------- reads ----------

    @Transactional(readOnly = true)
    public List<RetakeView> ofSection(Integer sectionId) {
        return retakes.findBySection(sectionId).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<RetakeView> ofTaughtSection(String teacherEmail, Integer sectionId) {
        teacherAccess.requireTeaches(teacherEmail, sectionId);
        return ofSection(sectionId);
    }

    @Transactional(readOnly = true)
    public List<RetakeView> mine(String studentEmail) {
        User user = users.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));
        Student student = students.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));
        return retakes.findByStudent(student.getId()).stream().map(this::view).toList();
    }

    // ---------- staff ----------

    // READ COMMITTED, here and below: once the section is locked, read what others saved meanwhile.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RetakeView allow(Integer enrollmentId, AllowRetakeRequest request) {
        LocalDateTime examAt = InputValidation.requireValue(request.examAt(), "examAt");
        String place = InputValidation.requireText(request.place(), "place", 100);
        Enrollment e = lockedEnrollment(enrollmentId);
        CourseSection section = e.getCourseSection();
        requireFailed(e);
        students.findByIdForUpdate(e.getStudent().getId());
        StudentStatus status = StudentStatus.of(students.findStatus(e.getStudent().getId()));
        if (status != StudentStatus.ACTIVE) {
            throw new IllegalStateException("Only active students can retake an exam. Current status: " + status.text());
        }
        if (retakes.findByEnrollmentId(enrollmentId).isPresent()) {
            throw new IllegalStateException("This student already has an exam retake in this course");
        }
        Integer courseId = section.getCourse().getId();
        if (enrollments.findSubmittedLetters(e.getStudent().getId(), courseId).stream().anyMatch(l -> !"F".equals(l))) {
            throw new IllegalStateException("The student has already passed this course");
        }
        if (enrollments.findByStudentId(e.getStudent().getId()).stream().anyMatch(o -> "ACTIVE".equals(o.getStatus())
                && o.getCourseSection().getCourse().getId().equals(courseId) && !o.getCourseSection().gradesLocked()
                && !"CANCELLED".equals(o.getCourseSection().getStatus()))) {
            throw new IllegalStateException("The student is already taking this course again");
        }
        List<Assessment> finals = assessments.findByCourseSectionId(section.getId()).stream()
                .filter(a -> a.getType() == Assessment.AssessmentType.FINAL).toList();
        if (finals.size() != 1) {
            throw new IllegalStateException("An exam retake needs exactly one assessment of the type Final in the section; it has "
                    + finals.size());
        }
        Assessment exam = finals.get(0);
        FinalGradeResponse best = grades.withExamScore(section.getId(), e.getStudent().getId(), exam, exam.getMaxPoints());
        if (best.getFinalGrade().compareTo(PASS) < 0) {
            throw new IllegalStateException("Even full marks in the exam would give only "
                    + best.getFinalGrade().stripTrailingZeros().toPlainString() + "; the student must take the course again");
        }

        ExamRetake r = new ExamRetake();
        r.setEnrollment(e);
        r.setAssessment(exam);
        r.setExamAt(examAt.withSecond(0).withNano(0));
        r.setPlace(place);
        retakes.saveAndFlush(r);
        audit.record(event("EXAM_RETAKE_ALLOWED", "enrollment", enrollmentId).section(section.getId()).student(e.getStudent())
                .after(values("examAt", r.getExamAt().toString(), "place", place)));
        String course = GradeSubmissionService.courseName(section);
        String when = Notifications.when(r.getExamAt());
        notifications.send(e.getStudent().getUser(), EmailKind.EXAM_RETAKE, "Exam retake: " + course,
                "You can take the final exam of " + course + " again: " + when + ", " + place
                        + ". The better of your two exam scores will count.", "/");
        notifications.sendToTeachersOf(section.getId(), EmailKind.EXAM_RETAKE_TO_GRADE, "Exam retake: " + course,
                name(e) + " will take the final exam of " + course + " again: " + when + ", " + place
                        + ". Please enter the score afterwards.", "/sections/" + section.getId());
        return view(r);
    }

    /** An exam still to be graded is unfinished work: refuses to change the student's status or role before it is. */
    static void requireNoneWaiting(ExamRetakeRepository retakes, Student student) {
        if (retakes.countWaitingByStudent(student.getId()) > 0) {
            User u = student.getUser();
            throw new IllegalStateException(u.getFirstName() + " " + u.getLastName()
                    + " has an exam retake without a score. Cancel it first, or wait until it is graded.");
        }
    }

    /** Only while there is no score yet. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void cancel(Integer enrollmentId) {
        Enrollment e = lockedEnrollment(enrollmentId);
        ExamRetake r = retakeOf(enrollmentId);
        if (r.getScore() != null) {
            throw new IllegalStateException("This exam retake already has a score");
        }
        cancel(e, r);
    }

    /**
     * After a reopened section's grades are submitted again: a student who no longer failed needs no retake, and the
     * grade before a graded retake may have changed.
     */
    void gradesSubmitted(Integer sectionId) {
        for (ExamRetake r : retakes.findBySection(sectionId)) {
            Enrollment e = r.getEnrollment();
            boolean active = "ACTIVE".equals(e.getStatus());
            if (r.getScore() == null) {
                if (!active || !"F".equals(e.getLetterGrade())) {
                    cancel(e, r);
                }
            } else if (active) {
                FinalGradeResponse before = grades.withoutRetake(sectionId, e.getStudent().getId());
                r.setPreviousGrade(before.getFinalGrade());
                r.setPreviousLetter(before.getLetterGrade());
            }
        }
    }

    private void cancel(Enrollment e, ExamRetake r) {
        retakes.delete(r);
        audit.record(event("EXAM_RETAKE_CANCELLED", "enrollment", e.getId()).section(e.getCourseSection().getId())
                .student(e.getStudent()).before(values("examAt", r.getExamAt().toString(), "place", r.getPlace())));
        String course = GradeSubmissionService.courseName(e.getCourseSection());
        notifications.send(e.getStudent().getUser(), EmailKind.EXAM_RETAKE, "Exam retake cancelled: " + course,
                "Your exam retake in " + course + " on " + Notifications.when(r.getExamAt()) + " was cancelled.", "/");
        notifications.sendToTeachersOf(e.getCourseSection().getId(), EmailKind.EXAM_RETAKE_TO_GRADE,
                "Exam retake cancelled: " + course, "The exam retake of " + name(e) + " in " + course + " on "
                        + Notifications.when(r.getExamAt()) + " was cancelled.", "/sections/" + e.getCourseSection().getId());
    }

    /** Takes a wrongly entered score away again, and with it its effect on the final grade. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RetakeView removeScore(Integer enrollmentId) {
        Enrollment e = lockedEnrollment(enrollmentId);
        requireSubmitted(e);
        ExamRetake r = retakeOf(enrollmentId);
        if (r.getScore() == null) {
            throw new IllegalStateException("This exam retake has no score yet");
        }
        var before = values("score", r.getScore(), "finalGrade", e.getFinalGrade(), "letterGrade", e.getLetterGrade());
        r.setScore(null);
        r.setPreviousGrade(null);
        r.setPreviousLetter(null);
        retakes.saveAndFlush(r);
        saveGrade(e);
        audit.record(event("EXAM_RETAKE_SCORE_REMOVED", "enrollment", enrollmentId).section(e.getCourseSection().getId())
                .student(e.getStudent()).before(before)
                .after(values("score", null, "finalGrade", e.getFinalGrade(), "letterGrade", e.getLetterGrade())));
        return view(r);
    }

    // ---------- teacher ----------

    /** Once: afterwards only an admin can take the score away, like submitted final grades. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RetakeView score(String teacherEmail, Integer enrollmentId, BigDecimal score) {
        Enrollment found = enrollments.findById(enrollmentId)
                .orElseThrow(() -> new IllegalArgumentException("Enrollment not found: " + enrollmentId));
        teacherAccess.requireTeaches(teacherEmail, found.getCourseSection().getId());
        InputValidation.requireValue(score, "score");
        Enrollment e = lockedEnrollment(enrollmentId);
        ExamRetake r = retakeOf(enrollmentId);
        if (r.getScore() != null) {
            throw new IllegalStateException("This exam retake already has a score");
        }
        requireFailed(e);
        if (r.getExamAt().isAfter(LocalDateTime.now(clock))) {
            throw new IllegalStateException("This exam has not taken place yet");
        }
        if (score.signum() < 0 || score.compareTo(r.getAssessment().getMaxPoints()) > 0) {
            throw new IllegalArgumentException("Score must be between 0 and "
                    + r.getAssessment().getMaxPoints().stripTrailingZeros().toPlainString());
        }
        var before = values("finalGrade", e.getFinalGrade(), "letterGrade", e.getLetterGrade());
        r.setPreviousGrade(e.getFinalGrade());
        r.setPreviousLetter(e.getLetterGrade());
        r.setScore(score.setScale(2, RoundingMode.HALF_UP));
        retakes.saveAndFlush(r);
        saveGrade(e);
        audit.record(event("EXAM_RETAKE_GRADED", "enrollment", enrollmentId).section(e.getCourseSection().getId())
                .student(e.getStudent()).before(before)
                .after(values("score", r.getScore(), "finalGrade", e.getFinalGrade(), "letterGrade", e.getLetterGrade())));
        String course = GradeSubmissionService.courseName(e.getCourseSection());
        notifications.send(e.getStudent().getUser(), EmailKind.EXAM_RETAKE, "Exam retake graded: " + course,
                "Your exam retake in " + course + " was graded. You can see your final grade in your transcript.", "/transcript");
        return view(r);
    }

    // ---------- helpers ----------

    private void saveGrade(Enrollment e) {
        FinalGradeResponse now = grades.calculate(e.getCourseSection().getId(), e.getStudent().getId());
        e.setFinalGrade(now.getFinalGrade());
        e.setLetterGrade(now.getLetterGrade());
        enrollments.saveAndFlush(e);
        transcripts.saveGpa(e.getStudent());
    }

    /** The section is locked for the transaction, so its grades are not reopened or submitted meanwhile. */
    private Enrollment lockedEnrollment(Integer enrollmentId) {
        Enrollment e = enrollments.findById(enrollmentId)
                .orElseThrow(() -> new IllegalArgumentException("Enrollment not found: " + enrollmentId));
        sections.findByIdForUpdate(e.getCourseSection().getId());
        return e;
    }

    private ExamRetake retakeOf(Integer enrollmentId) {
        return retakes.findByEnrollmentId(enrollmentId)
                .orElseThrow(() -> new IllegalStateException("This student has no exam retake in this course"));
    }

    private static void requireSubmitted(Enrollment e) {
        if (!e.getCourseSection().gradesLocked()) {
            throw new IllegalStateException("Final grades for this section have not been submitted");
        }
    }

    private static void requireFailed(Enrollment e) {
        requireSubmitted(e);
        if (!"ACTIVE".equals(e.getStatus()) || !"F".equals(e.getLetterGrade())) {
            throw new IllegalStateException("Only a student who failed the course can retake its exam");
        }
    }

    private static String name(Enrollment e) {
        User u = e.getStudent().getUser();
        return u.getFirstName() + " " + u.getLastName();
    }

    private RetakeView view(ExamRetake r) {
        Enrollment e = r.getEnrollment();
        CourseSection s = e.getCourseSection();
        // While grades are reopened, the final grade may still change: show none, as elsewhere.
        boolean submitted = s.gradesLocked();
        return new RetakeView(e.getId(), e.getStudent().getId(), name(e), s.getId(), s.getCourse().getCourseCode(),
                s.getCourse().getCourseName(), r.getAssessment().getTitle(), r.getAssessment().getMaxPoints(), r.getExamAt(),
                r.getPlace(), submitted && r.getScore() == null ? scoreToPass(r) : null, r.getScore(), r.getPreviousGrade(),
                r.getPreviousLetter(), submitted ? e.getFinalGrade() : null, submitted ? e.getLetterGrade() : null);
    }

    /** Null when the exam cannot decide it (no weight). */
    private BigDecimal scoreToPass(ExamRetake r) {
        Assessment exam = r.getAssessment();
        if (exam.getWeight() == null || exam.getWeight().signum() <= 0) {
            return null;
        }
        BigDecimal without = grades.withExamScore(r.getEnrollment().getCourseSection().getId(),
                r.getEnrollment().getStudent().getId(), exam, BigDecimal.ZERO).getFinalGrade();
        return PASS.subtract(without).multiply(exam.getMaxPoints()).divide(exam.getWeight(), 2, RoundingMode.CEILING)
                .max(BigDecimal.ZERO);
    }
}
