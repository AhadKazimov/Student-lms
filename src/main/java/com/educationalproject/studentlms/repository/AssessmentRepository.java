package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Assessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssessmentRepository extends JpaRepository<Assessment, Integer> {
    List<Assessment> findByCourseSectionId(Integer courseSectionId);

    boolean existsByCourseSectionId(Integer courseSectionId);
}
