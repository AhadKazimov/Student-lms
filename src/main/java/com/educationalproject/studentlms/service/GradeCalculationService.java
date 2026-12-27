package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.TeacherViews;
import com.educationalproject.studentlms.dto.AssessmentGradeDetail;
import com.educationalproject.studentlms.dto.FinalGradeResponse;
import com.educationalproject.studentlms.entity.*;
import com.educationalproject.studentlms.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.educationalproject.studentlms.service.AuditService.event;
import static com.educationalproject.studentlms.service.AuditService.values;

@Service
public class GradeCalculationService {

    private final AssessmentRepository assessmentRepository;
    private final SubmissionRepository submissionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;
    private final UserRepository userRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;

    private final ExamRetakeRepository examRetakeRepository;
    private final AuditService audit;

    public GradeCalculationService(AssessmentRepository assessmentRepository,
                                   SubmissionRepository submissionRepository,
                                   EnrollmentRepository enrollmentRepository,
                                   StudentRepository studentRepository,
                                   TeacherRepository teacherRepository,
                                   UserRepository userRepository,
                                   TeacherCourseSectionRepository teacherCourseSectionRepository,
                                   ExamRetakeRepository examRetakeRepository,
                                   AuditService audit) {
        this.examRetakeRepository = examRetakeRepository;
        this.audit = audit;
        this.assessmentRepository = assessmentRepository;
        this.submissionRepository = submissionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
        this.userRepository = userRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
    }

    @Transactional
    public FinalGradeResponse teacherCalculate(String teacherEmail, Integer courseSectionId, Integer studentId) {
        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + teacherEmail));
        Teacher teacher = teacherRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No teacher profile for this user"));

        boolean teachesThisSection = teacherCourseSectionRepository
                .existsByTeacherIdAndCourseSectionId(teacher.getId(), courseSectionId);
        if (!teachesThisSection) {
            throw new SecurityException("You do not teach this course section");
        }

        FinalGradeResponse response = calculate(courseSectionId, studentId);

        Enrollment enrollment = enrollmentRepository.findByStudentIdAndCourseSectionId(studentId, courseSectionId)
                .orElseThrow(() -> new IllegalArgumentException("Enrollment not found for this student/section"));
        saveFinalGrade(enrollment, response, courseSectionId);

        return response;
    }

    /**
     * Works out and saves the final grade of every ACTIVE student in the section, in one go.
     * Fails as a whole (nothing saved) if the weights do not add up to 100%.
     */
    @Transactional
    public List<TeacherViews.ClassGrade> teacherCalculateAll(String teacherEmail, Integer courseSectionId) {
        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + teacherEmail));
        Teacher teacher = teacherRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No teacher profile for this user"));
        if (!teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(teacher.getId(), courseSectionId)) {
            throw new SecurityException("You do not teach this course section");
        }

        List<TeacherViews.ClassGrade> grades = new java.util.ArrayList<>();
        for (Enrollment enrollment : enrollmentRepository.findWithStudentsBySectionId(courseSectionId)) {
            if (!"ACTIVE".equalsIgnoreCase(enrollment.getStatus())) {
                continue;
            }
            FinalGradeResponse response = calculate(courseSectionId, enrollment.getStudent().getId());
            saveFinalGrade(enrollment, response, courseSectionId);
            User u = enrollment.getStudent().getUser();
            grades.add(new TeacherViews.ClassGrade(enrollment.getStudent().getId(),
                    u.getFirstName() + " " + u.getLastName(), response.getFinalGrade(), response.getLetterGrade()));
        }
        grades.sort(java.util.Comparator.comparing(TeacherViews.ClassGrade::studentName, String.CASE_INSENSITIVE_ORDER));
        return grades;
    }

    /** Saves the final grade, and records it in the audit log when it changed. */
    private void saveFinalGrade(Enrollment enrollment, FinalGradeResponse response, Integer courseSectionId) {
        enrollment.getCourseSection().requireGradesOpen();
        var before = values("finalGrade", enrollment.getFinalGrade(), "letterGrade", enrollment.getLetterGrade());
        enrollment.setFinalGrade(response.getFinalGrade());
        enrollment.setLetterGrade(response.getLetterGrade());
        enrollmentRepository.save(enrollment);
        var after = values("finalGrade", enrollment.getFinalGrade(), "letterGrade", enrollment.getLetterGrade());
        if (AuditService.differs(before, after)) {
            audit.record(event("FINAL_GRADE_SET", "enrollment", enrollment.getId())
                    .section(courseSectionId)
                    .student(enrollment.getStudent())
                    .before(before).after(after));
        }
    }

    public FinalGradeResponse studentViewGrade(String studentEmail, Integer courseSectionId) {
        User user = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));
        Student student = studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));

        boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseSectionId(student.getId(), courseSectionId);
        if (!enrolled) {
            throw new SecurityException("You are not enrolled in this course section");
        }

        return calculate(courseSectionId, student.getId());
    }

    /** The better of the exam and its graded retake, if there was one, counts. */
    FinalGradeResponse calculate(Integer courseSectionId, Integer studentId) {
        return examRetakeRepository.findByEnrollmentStudentIdAndEnrollmentCourseSectionId(studentId, courseSectionId)
                .filter(r -> r.getScore() != null)
                .map(r -> calculate(courseSectionId, studentId, r.getAssessment().getId(), r.getScore(), true))
                .orElseGet(() -> calculate(courseSectionId, studentId, null, null, false));
    }

    /** The final grade as if there had been no exam retake. */
    FinalGradeResponse withoutRetake(Integer courseSectionId, Integer studentId) {
        return calculate(courseSectionId, studentId, null, null, false);
    }

    /** What the final grade would be with this score in the exam, whatever they got in it. */
    FinalGradeResponse withExamScore(Integer courseSectionId, Integer studentId, Assessment exam, BigDecimal score) {
        return calculate(courseSectionId, studentId, exam.getId(), score, false);
    }

    /** examId: the assessment whose score is examScore instead, or only when that is better (ifBetter). */
    private FinalGradeResponse calculate(Integer courseSectionId, Integer studentId, Integer examId, BigDecimal examScore,
                                         boolean ifBetter) {
        List<Assessment> assessments = assessmentRepository.findByCourseSectionId(courseSectionId);

        BigDecimal totalWeight = assessments.stream()
                .map(Assessment::getWeight)
                .filter(w -> w != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalWeight.compareTo(BigDecimal.valueOf(100)) != 0) {
            throw new IllegalStateException(
                    "Assessment weights for this section sum to " + totalWeight +
                            "%, not 100%. Fix the weights before calculating a final grade.");
        }

        for (Assessment assessment : assessments) {
            if (assessment.getMaxPoints() == null || assessment.getMaxPoints().signum() <= 0) {
                throw new IllegalStateException("Assessment '" + assessment.getTitle()
                        + "' has no valid max points. Fix it before calculating a final grade.");
            }
        }

        List<AssessmentGradeDetail> breakdown = new ArrayList<>();
        BigDecimal finalGrade = BigDecimal.ZERO;
        BigDecimal gradedWeight = BigDecimal.ZERO;

        for (Assessment assessment : assessments) {
            Optional<Submission> submissionOpt =
                    submissionRepository.findByAssessmentIdAndStudentId(assessment.getId(), studentId);

            AssessmentGradeDetail detail = new AssessmentGradeDetail();
            detail.setTitle(assessment.getTitle());
            detail.setType(assessment.getType().name());
            detail.setWeight(assessment.getWeight());
            detail.setMaxPoints(assessment.getMaxPoints());

            // A GRADED submission without a score is treated as not graded yet
            BigDecimal score = submissionOpt.filter(s -> "GRADED".equals(s.getStatus())).map(Submission::getScore).orElse(null);
            if (assessment.getId() != null && assessment.getId().equals(examId)
                    && (!ifBetter || score == null || examScore.compareTo(score) > 0)) {
                score = examScore;
                detail.setRetake(ifBetter);
            }
            if (score != null) {
                detail.setScore(score);
                detail.setStatus("GRADED");

                BigDecimal contribution = score
                        .divide(assessment.getMaxPoints(), 6, RoundingMode.HALF_UP)
                        .multiply(assessment.getWeight());
                detail.setContribution(contribution.setScale(2, RoundingMode.HALF_UP));
                finalGrade = finalGrade.add(contribution);
                gradedWeight = gradedWeight.add(assessment.getWeight());
            } else {
                detail.setScore(null);
                detail.setStatus(submissionOpt.isPresent() ? "SUBMITTED_NOT_GRADED" : "NOT_SUBMITTED");
                detail.setContribution(BigDecimal.ZERO);
            }

            breakdown.add(detail);
        }

        finalGrade = finalGrade.setScale(2, RoundingMode.HALF_UP);

        FinalGradeResponse response = new FinalGradeResponse();
        response.setStudentId(studentId);
        response.setCourseSectionId(courseSectionId);
        response.setFinalGrade(finalGrade);
        response.setLetterGrade(toLetterGrade(finalGrade));
        if (gradedWeight.signum() > 0) {
            BigDecimal percent = finalGrade.multiply(BigDecimal.valueOf(100)).divide(gradedWeight, 2, RoundingMode.HALF_UP);
            response.setGradedPercent(percent);
            response.setGradedLetter(toLetterGrade(percent));
        }
        response.setBreakdown(breakdown);
        return response;
    }

    /** A grade on the work graded so far: points earned out of the weight graded, as a percentage. */
    record SoFar(BigDecimal percent, String letter) {
    }

    /**
     * One student's grade on their graded submissions in a section, worked out as the student sees it. Null when there
     * are none. Unlike a final grade it does not need the weights to add up to 100%.
     */
    static SoFar soFar(List<Submission> graded) {
        BigDecimal earned = BigDecimal.ZERO;
        BigDecimal weight = BigDecimal.ZERO;
        for (Submission s : graded) {
            Assessment a = s.getAssessment();
            earned = earned.add(s.getScore().divide(a.getMaxPoints(), 6, RoundingMode.HALF_UP).multiply(a.getWeight()));
            weight = weight.add(a.getWeight());
        }
        if (weight.signum() == 0) {
            return null;
        }
        BigDecimal percent = earned.setScale(2, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).divide(weight, 2, RoundingMode.HALF_UP);
        return new SoFar(percent, toLetterGrade(percent));
    }

    private static String toLetterGrade(BigDecimal grade) {
        double g = grade.doubleValue();
        if (g >= 90) return "A";
        if (g >= 80) return "B";
        if (g >= 70) return "C";
        if (g >= 60) return "D";
        return "F";
    }
}