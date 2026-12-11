package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.ExamSubmission;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ExamSubmissionRepository extends JpaRepository<ExamSubmission, Integer> {
    List<ExamSubmission> findByTeacherId(Integer teacherId);
    List<ExamSubmission> findByStatus(ExamSubmission.ExamStatus status);

    boolean existsByCourseSectionId(Integer courseSectionId);
}
