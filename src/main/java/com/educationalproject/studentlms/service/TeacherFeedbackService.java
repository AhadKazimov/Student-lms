package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.util.InputValidation;
import com.educationalproject.studentlms.dto.SubmitFeedbackRequest;
import com.educationalproject.studentlms.dto.TeacherFeedbackResponse;
import com.educationalproject.studentlms.entity.*;
import com.educationalproject.studentlms.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TeacherFeedbackService {

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final TeacherRepository teacherRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final TeacherFeedbackRepository teacherFeedbackRepository;
    private final TeacherCourseSectionRepository teacherCourseSectionRepository;

    public TeacherFeedbackService(UserRepository userRepository,
                                  StudentRepository studentRepository,
                                  TeacherRepository teacherRepository,
                                  CourseSectionRepository courseSectionRepository,
                                  EnrollmentRepository enrollmentRepository,
                                  TeacherFeedbackRepository teacherFeedbackRepository,
                                  TeacherCourseSectionRepository teacherCourseSectionRepository) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.teacherRepository = teacherRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.teacherFeedbackRepository = teacherFeedbackRepository;
        this.teacherCourseSectionRepository = teacherCourseSectionRepository;
    }

    @Transactional
    public TeacherFeedbackResponse submit(String studentEmail, SubmitFeedbackRequest request) {
        if (request.getRating() == null) {
            throw new IllegalArgumentException("rating is required");
        }
        if (request.getRating() < 1 || request.getRating() > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5");
        }

        User user = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));
        Student student = studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));

        CourseSection courseSection = courseSectionRepository.findById(request.getCourseSectionId())
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + request.getCourseSectionId()));

        boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseSectionId(student.getId(), courseSection.getId());
        if (!enrolled) {
            throw new SecurityException("You are not enrolled in this course section");
        }

        Teacher teacher = teacherRepository.findById(request.getTeacherId())
                .orElseThrow(() -> new IllegalArgumentException("Teacher not found: " + request.getTeacherId()));

        if (!teacherCourseSectionRepository.existsByTeacherIdAndCourseSectionId(teacher.getId(), courseSection.getId())) {
            throw new IllegalArgumentException("This teacher does not teach this course section");
        }
        if (teacherFeedbackRepository.existsByStudentIdAndTeacherIdAndCourseSectionId(
                student.getId(), teacher.getId(), courseSection.getId())) {
            throw new IllegalStateException("You have already given feedback for this teacher in this course section");
        }

        TeacherFeedback feedback = new TeacherFeedback();
        feedback.setTeacher(teacher);
        feedback.setStudent(student);
        feedback.setCourseSection(courseSection);
        feedback.setRating(request.getRating());
        feedback.setComment(InputValidation.optionalText(request.getComment(), "comment", 1000));
        feedback = teacherFeedbackRepository.save(feedback);

        TeacherFeedbackResponse response = new TeacherFeedbackResponse();
        response.setFeedbackId(feedback.getId());
        response.setRating(feedback.getRating());
        response.setComment(feedback.getComment());
        response.setSectionCode(courseSection.getSectionCode());
        return response;
    }

    public List<TeacherFeedbackResponse> getFeedbackForTeacher(Integer teacherId) {
        List<TeacherFeedback> feedbackList = teacherFeedbackRepository.findByTeacherId(teacherId);
        return feedbackList.stream().map(f -> {
            TeacherFeedbackResponse response = new TeacherFeedbackResponse();
            response.setFeedbackId(f.getId());
            response.setRating(f.getRating());
            response.setComment(f.getComment());
            response.setSectionCode(f.getCourseSection().getSectionCode());
            return response;
        }).toList();
    }
}