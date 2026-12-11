package com.educationalproject.studentlms.service;

import com.educationalproject.studentlms.dto.CourseGradeDetail;
import com.educationalproject.studentlms.dto.TranscriptResponse;
import com.educationalproject.studentlms.entity.Enrollment;
import com.educationalproject.studentlms.entity.Student;
import com.educationalproject.studentlms.entity.User;
import com.educationalproject.studentlms.repository.EnrollmentRepository;
import com.educationalproject.studentlms.repository.StudentRepository;
import com.educationalproject.studentlms.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class TranscriptService {

    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;

    public TranscriptService(EnrollmentRepository enrollmentRepository,
                             StudentRepository studentRepository,
                             UserRepository userRepository) {
        this.enrollmentRepository = enrollmentRepository;
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
    }

    public TranscriptResponse getTranscriptByEmail(String studentEmail) {
        User user = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));
        Student student = studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));
        return buildTranscript(student);
    }

    @Transactional
    public TranscriptResponse getTranscriptById(Integer studentId) {
        Student student = studentRepository.findById(studentId)
                .orElseThrow(() -> new IllegalArgumentException("Student not found: " + studentId));
        TranscriptResponse response = buildTranscript(student);

        student.setCurrentGpa(response.getCumulativeGpa());
        studentRepository.save(student);

        return response;
    }

    private TranscriptResponse buildTranscript(Student student) {
        List<Enrollment> enrollments = enrollmentRepository.findByStudentId(student.getId());

        List<CourseGradeDetail> courses = new ArrayList<>();
        BigDecimal totalGradePoints = BigDecimal.ZERO;
        int totalCredits = 0;

        for (Enrollment enrollment : enrollments) {
            if (enrollment.getFinalGrade() == null || enrollment.getLetterGrade() == null) {
                continue;
            }

            var course = enrollment.getCourseSection().getCourse();
            Integer credits = course.getCredits() != null ? course.getCredits() : 0;

            CourseGradeDetail detail = new CourseGradeDetail();
            detail.setCourseCode(course.getCourseCode());
            detail.setCourseName(course.getCourseName());
            detail.setCredits(credits);
            detail.setSectionCode(enrollment.getCourseSection().getSectionCode());
            detail.setFinalGrade(enrollment.getFinalGrade());
            detail.setLetterGrade(enrollment.getLetterGrade());
            courses.add(detail);

            BigDecimal gradePoint = letterToGradePoint(enrollment.getLetterGrade());
            totalGradePoints = totalGradePoints.add(gradePoint.multiply(BigDecimal.valueOf(credits)));
            totalCredits += credits;
        }

        BigDecimal cumulativeGpa = totalCredits > 0
                ? totalGradePoints.divide(BigDecimal.valueOf(totalCredits), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        TranscriptResponse response = new TranscriptResponse();
        response.setStudentId(student.getId());
        response.setCumulativeGpa(cumulativeGpa);
        response.setTotalCreditsCompleted(totalCredits);
        response.setCourses(courses);
        return response;
    }

    private BigDecimal letterToGradePoint(String letter) {
        return switch (letter) {
            case "A" -> BigDecimal.valueOf(4.0);
            case "B" -> BigDecimal.valueOf(3.0);
            case "C" -> BigDecimal.valueOf(2.0);
            case "D" -> BigDecimal.valueOf(1.0);
            default -> BigDecimal.ZERO;
        };
    }
}