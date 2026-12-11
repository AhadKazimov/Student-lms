package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.CourseSection;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseSectionRepository extends JpaRepository<CourseSection, Integer> {
}