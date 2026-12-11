package com.educationalproject.studentlms.repository;

import java.util.List;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.educationalproject.studentlms.entity.Submission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Integer> {
    boolean existsByAssessmentIdAndStudentId(Integer assessmentId, Integer studentId);
    Optional<Submission> findByAssessmentIdAndStudentId(Integer assessmentId, Integer studentId);

    @Query("""
            select s from Submission s
            where s.student.id = :studentId and s.assessment.courseSection.id = :sectionId
            """)
    List<Submission> findByStudentInSection(@Param("studentId") Integer studentId, @Param("sectionId") Integer sectionId);
}
