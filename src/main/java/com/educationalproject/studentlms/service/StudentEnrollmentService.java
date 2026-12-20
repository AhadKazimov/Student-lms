package com.educationalproject.studentlms.service;

import org.springframework.transaction.annotation.Isolation;
import com.educationalproject.studentlms.dto.EnrollRequest;
import com.educationalproject.studentlms.dto.EnrollmentResponse;
import com.educationalproject.studentlms.dto.MaterialResponse;
import com.educationalproject.studentlms.entity.*;
import com.educationalproject.studentlms.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class StudentEnrollmentService {

    private static final String SECTION_OPEN = "ACTIVE";
    private static final String ENROLLMENT_ACTIVE = "ACTIVE";

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final MaterialRepository materialRepository;
    private final ClassScheduleRepository classScheduleRepository;

    public StudentEnrollmentService(UserRepository userRepository,
                                    StudentRepository studentRepository,
                                    CourseSectionRepository courseSectionRepository,
                                    EnrollmentRepository enrollmentRepository,
                                    MaterialRepository materialRepository,
                                    ClassScheduleRepository classScheduleRepository) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.courseSectionRepository = courseSectionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.materialRepository = materialRepository;
        this.classScheduleRepository = classScheduleRepository;
    }

    // READ COMMITTED: once the section lock is granted, the count must see what others committed meanwhile.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public EnrollmentResponse enroll(String studentEmail, EnrollRequest request) {
        User user = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));

        Student student = studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));

        if (request.getCourseSectionId() == null) {
            throw new IllegalArgumentException("courseSectionId is required");
        }
        CourseSection courseSection = courseSectionRepository.findByIdForUpdate(request.getCourseSectionId())
                .orElseThrow(() -> new IllegalArgumentException("Course section not found: " + request.getCourseSectionId()));

        if (!SECTION_OPEN.equalsIgnoreCase(courseSection.getStatus())) {
            throw new IllegalStateException("This course section is not open for enrollment");
        }
        courseSection.requireGradesOpen();
        if (enrollmentRepository.existsByStudentIdAndCourseSectionId(student.getId(), courseSection.getId())) {
            throw new IllegalStateException("Already enrolled in this course section");
        }
        EnrollmentRules.requireFits(enrollmentRepository, classScheduleRepository, student, courseSection);
        Integer capacity = courseSection.getCapacity();
        if (capacity != null
                && enrollmentRepository.countByCourseSectionIdAndStatus(courseSection.getId(), ENROLLMENT_ACTIVE) >= capacity) {
            throw new IllegalStateException("This course section is full");
        }

        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setCourseSection(courseSection);
        enrollment.setEnrollmentDate(LocalDate.now());
        enrollment.setStatus(ENROLLMENT_ACTIVE);
        enrollment = enrollmentRepository.save(enrollment);

        EnrollmentResponse response = new EnrollmentResponse();
        response.setEnrollmentId(enrollment.getId());
        response.setCourseCode(courseSection.getCourse().getCourseCode());
        response.setCourseName(courseSection.getCourse().getCourseName());
        response.setSectionCode(courseSection.getSectionCode());
        response.setStatus(enrollment.getStatus());
        return response;
    }

    public List<MaterialResponse> getMaterialsForSection(String studentEmail, Integer courseSectionId) {
        User user = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + studentEmail));

        Student student = studentRepository.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("No student profile for this user"));

        boolean enrolled = enrollmentRepository.existsByStudentIdAndCourseSectionId(student.getId(), courseSectionId);
        if (!enrolled) {
            throw new SecurityException("You are not enrolled in this course section");
        }

        List<Material> materials = materialRepository.findByCourseSectionId(courseSectionId);
        return materials.stream().map(m -> {
            MaterialResponse response = new MaterialResponse();
            response.setMaterialId(m.getId());
            response.setTitle(m.getTitle());
            response.setDescription(m.getDescription());
            response.setFileUrl(m.getFileUrl());
            response.setMaterialType(m.getMaterialType());
            response.setCourseSectionCode(m.getCourseSection().getSectionCode());
            return response;
        }).toList();
    }
}