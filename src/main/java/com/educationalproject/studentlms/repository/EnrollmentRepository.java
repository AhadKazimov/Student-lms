package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Enrollment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Integer> {
    boolean existsByStudentIdAndCourseSectionId(Integer studentId, Integer courseSectionId);
    List<Enrollment> findByStudentId(Integer studentId);
    Optional<Enrollment> findByStudentIdAndCourseSectionId(Integer studentId, Integer courseSectionId);
    long countByCourseSectionIdAndStatus(Integer courseSectionId, String status);
}