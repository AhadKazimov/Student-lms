package com.educationalproject.studentlms.repository;

import com.educationalproject.studentlms.entity.TeacherFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TeacherFeedbackRepository extends JpaRepository<TeacherFeedback, Integer> {
    List<TeacherFeedback> findByTeacherId(Integer teacherId);

    boolean existsByStudentIdAndTeacherIdAndCourseSectionId(Integer studentId, Integer teacherId, Integer courseSectionId);

    boolean existsByCourseSectionId(Integer courseSectionId);
}
