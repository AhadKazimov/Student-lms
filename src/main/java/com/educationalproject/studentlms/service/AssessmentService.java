package com.educationalproject.studentlms.service;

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

    public AssessmentService(UserRepository userRepository,
                             TeacherRepository teacherRepository,
                             CourseSectionRepository courseSectionRepository,
                             TeacherCourseSectionRepository teacherCourseSectionRepository,
                             AssessmentRepository assessmentRepository) {
        this.userRepository = userRepository;
        this.teacherRepository = teacherRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
        this.assessmentRepository = assessmentRepository;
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
        if (request.getMaxPoints() == null || request.getMaxPoints().signum() <= 0) {
            throw new IllegalArgumentException("maxPoints must be greater than 0");
        }
        if (request.getWeight() == null || request.getWeight().signum() <= 0
                || request.getWeight().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("weight must be greater than 0 and at most 100");
        }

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
}