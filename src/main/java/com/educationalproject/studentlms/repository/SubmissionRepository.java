package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Submission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Integer> {
    boolean existsByAssessmentIdAndStudentId(Integer assessmentId, Integer studentId);
    Optional<Submission> findByAssessmentIdAndStudentId(Integer assessmentId, Integer studentId);
}