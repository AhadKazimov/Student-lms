package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.TeacherCourseSection;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeacherCourseSectionRepository extends JpaRepository<TeacherCourseSection, Integer> {
    boolean existsByTeacherIdAndCourseSectionId(Integer teacherId, Integer courseSectionId);
}