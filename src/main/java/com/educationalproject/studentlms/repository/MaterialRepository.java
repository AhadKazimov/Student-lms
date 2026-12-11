package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.Material;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MaterialRepository extends JpaRepository<Material, Integer> {
    List<Material> findByCourseSectionId(Integer courseSectionId);

    boolean existsByCourseSectionId(Integer courseSectionId);
}
