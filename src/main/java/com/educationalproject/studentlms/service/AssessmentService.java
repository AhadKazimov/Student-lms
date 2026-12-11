package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.repository.SubmissionRepository;
import com.educationalproject.studentlms.dto.UpdateAssessmentRequest;
import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.util.RequestParsing;
import com.educationalproject.studentlms.dto.AssessmentResponse;
import com.educationalproject.studentlms.dto.CreateAssessmentRequest;
import com.educationalproject.studentlms.entity.*;
import com.educationalproject.studentlms.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class AssessmentService {

    private final UserRepository userRepository;
    private final TeacherRepository teacherRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;
    private final AssessmentRepository assessmentRepository;
    private final SubmissionRepository submissionRepository;
    private final TeacherAccess teacherAccess;

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public AssessmentService(UserRepository userRepository,
                             TeacherRepository teacherRepository,
                             CourseSectionRepository courseSectionRepository,
                             TeacherCourseSectionRepository teacherCourseSectionRepository,
                             AssessmentRepository assessmentRepository,
                             SubmissionRepository submissionRepository,
                             TeacherAccess teacherAccess) {
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.assessmentRepository = assessmentRepository;
        this.submissionRepository = submissionRepository;
        this.teacherAccess = teacherAccess;
    }

    @Transactional
    public AssessmentResponse createAssessment(String teacherEmail, CreateAssessmentRequest request) {
        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + teacherEmail));
        Teacher teacher = teacherRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No teacher profile for this user"));

        CourseSection courseSection = courseSectionRepository.findById(request.getCourseSectionId())
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + request.getCourseSectionId()));

        boolean teachesThisSection = teacherCourseSectionRepository
                .existsByTeacherIdAndCourseSectionId(teacher.getId(), courseSection.getId());
        if (!teachesThisSection) {
            throw new SecurityException("You do not teach this course section");
        }

        String title = InputValidation.requireText(request.getTitle(), "title", 150);
        checkPointsAndWeight(request.getMaxPoints(), request.getWeight());
        checkWeightFits(courseSection.getId(), null, request.getWeight());

        Assessment assessment = new Assessment();
        assessment.setCourseSection(courseSection);
        assessment.setTitle(title);
        assessment.setDescription(request.getDescription());
        assessment.setType(RequestParsing.parseEnum(Assessment.AssessmentType.class, request.getType(), "type"));
        assessment.setMaxPoints(request.getMaxPoints());
        assessment.setWeight(request.getWeight());
        if (request.getDueDate() != null && !request.getDueDate().isBlank()) {
            assessment.setDueDate(RequestParsing.parseDateTime(request.getDueDate(), "dueDate"));
        }
        assessment = assessmentRepository.save(assessment);

        AssessmentResponse response = new AssessmentResponse();
        response.setAssessmentId(assessment.getId());
        response.setTitle(assessment.getTitle());
        response.setType(assessment.getType().name());
        response.setMaxPoints(assessment.getMaxPoints());
        response.setWeight(assessment.getWeight());
        response.setSectionCode(courseSection.getSectionCode());
        return response;
    }

    /** Replaces the assessment's details. The section cannot change. */
    @Transactional
    public AssessmentResponse updateAssessment(String teacherEmail, Integer assessmentId, UpdateAssessmentRequest request) {
        Assessment assessment = findOwn(teacherEmail, assessmentId);
        String title = InputValidation.requireText(request.getTitle(), "title", 150);
        Assessment.AssessmentType type = RequestParsing.parseEnum(Assessment.AssessmentType.class, request.getType(), "type");
        checkPointsAndWeight(request.getMaxPoints(), request.getWeight());
        checkWeightFits(assessment.getCourseSection().getId(), assessment.getId(), request.getWeight());
        BigDecimal highest = submissionRepository.findHighestScore(assessment.getId());
        if (highest != null && request.getMaxPoints().compareTo(highest) < 0) {
            throw new IllegalStateException("maxPoints cannot be below a score already given ("
                    + highest.stripTrailingZeros().toPlainString() + ")");
        }

        assessment.setTitle(title);
        assessment.setDescription(request.getDescription());
        assessment.setType(type);
        assessment.setMaxPoints(request.getMaxPoints());
        assessment.setWeight(request.getWeight());
        assessment.setDueDate(request.getDueDate() == null || request.getDueDate().isBlank()
                ? null : RequestParsing.parseDateTime(request.getDueDate(), "dueDate"));
        assessmentRepository.save(assessment);

        AssessmentResponse response = new AssessmentResponse();
        response.setAssessmentId(assessment.getId());
        response.setTitle(assessment.getTitle());
        response.setType(assessment.getType().name());
        response.setMaxPoints(assessment.getMaxPoints());
        response.setWeight(assessment.getWeight());
        response.setSectionCode(assessment.getCourseSection().getSectionCode());
        return response;
    }

    /** Deletes an assessment nobody has submitted to yet. */
    @Transactional
    public void deleteAssessment(String teacherEmail, Integer assessmentId) {
        Assessment assessment = findOwn(teacherEmail, assessmentId);
        if (submissionRepository.existsByAssessmentId(assessment.getId())) {
            throw new IllegalStateException("Students have already submitted work for this assessment; it cannot be deleted");
        }
        assessmentRepository.delete(assessment);
    }

    private Assessment findOwn(String teacherEmail, Integer assessmentId) {
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new IllegalArgumentException("Assessment not found: " + assessmentId));
        teacherAccess.requireTeaches(teacherEmail, assessment.getCourseSection().getId());
        return assessment;
    }

    private static void checkPointsAndWeight(BigDecimal maxPoints, BigDecimal weight) {
        if (maxPoints == null || maxPoints.signum() <= 0) {
            throw new IllegalArgumentException("maxPoints must be greater than 0");
        }
        if (weight == null || weight.signum() <= 0 || weight.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException("weight must be greater than 0 and at most 100");
        }
    }

    /** The section's weights may not add up to more than 100%. excludeId is the assessment being edited. */
    private void checkWeightFits(Integer sectionId, Integer excludeId, BigDecimal weight) {
        BigDecimal others = assessmentRepository.findByCourseSectionId(sectionId).stream()
                .filter(a -> !a.getId().equals(excludeId))
                .map(Assessment::getWeight)
                .filter(w -> w != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (others.add(weight).compareTo(HUNDRED) > 0) {
            BigDecimal left = HUNDRED.subtract(others).max(BigDecimal.ZERO);
            throw new IllegalStateException("Weights in this section would add up to "
                    + plain(others.add(weight)) + "%; only " + plain(left) + "% is left");
        }
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }
}
